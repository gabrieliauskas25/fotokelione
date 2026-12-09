# FotoRedaktorius – gynimo gidas

## Failai

```
app/src/main/java/lt/vilniustech/fotoredaktorius/
├── MainActivity.kt          ← pradžia; App() rodo vieną iš 3 ekranų
├── PhotoViewModel.kt        ← visa būsena ir veiksmai (ekranai, redaktorius, AI)
├── PhotoFiles.kt            ← išsaugojimas galerijoje, siuntimas el. paštu, vardo užrašas
├── ai/GeminiClient.kt       ← nuotraukos redagavimas su Gemini AI (HTTP + JSON)
├── camera/CameraScreen.kt   ← kamera (CameraX) ir peržiūra (ReviewScreen)
├── editor/
│   ├── EditorState.kt       ← kas uždėta ant nuotraukos
│   ├── Drawing.kt           ← kaip viskas nupiešiama (ekrane ir išsaugant)
│   ├── Filters.kt           ← filtrai: juodai balta, sepija, ryškinimas
│   └── EditorScreen.kt      ← redaktoriaus ekranas, įrankiai ir AI dialogas
res/drawable-nodpi/          ← objektų paveiksliukai: akiniai, triusio_ausys, karuna, usai
res/xml/file_paths.xml       ← FileProvider aplankas siuntimui
```

**Ekranų tvarka:** `CAMERA → REVIEW → EDITOR`. Kuris rodomas – `vm.screen` (`PhotoViewModel`).

## Reikalavimai → kodas

| Reikalavimas | Kur |
| --- | --- |
| Kamera valdoma iš savo programėlės | `CameraScreen.kt`: `ProcessCameraProvider`, `Preview`, `ImageCapture`, `PreviewView` |
| Leidimas naudoti kamerą | `CameraScreen` → `RequestPermission()`; manifeste `CAMERA` |
| Nufotografuoti | `takePhoto()` → `imageCapture.takePicture(...)` → `image.toBitmap()` |
| Parodyti nuotrauką, „iš naujo“ / „patvirtinti“ | `ReviewScreen` → `vm.backToCamera()` / `vm.confirmPhoto()` |
| Siųsti el. paštu + vardas, pavardė, grupė | `PhotoFiles.kt` → `stampAuthor()`, `sendByEmail()` (`ACTION_SEND`, `EXTRA_STREAM`, `FileProvider`) |
| Akiniai, triušio ausys… (paveiksliuko failas) | `StickerType` (`EditorState.kt`), `Stickers.load()` ir `drawImage` (`Drawing.kt`) |
| Sveikinimo tekstas | `vm.addText()`, piešiamas `drawText` (`Drawing.kt`) |
| Rėmelis, tempiamas, keičiamas dydis | `vm.toggleFrame()`, tempimas `onDrag`, dydis – slankiklis „Dydis“ (`setSizeFraction`) |
| Piešimas pirštu | `PhotoCanvas` → `pointerInput` + `detectDragGestures`; linija – `Stroke`, `drawPath` |
| Spalva ir storis | Paletė `PALETTE` → `vm.chooseColor()`; slankiklis „Storis“ → `setLineWidthFraction()` |
| Filtrai: sepija, juodai balta, sharpen | `Filters.kt` → `applyFilter()` (`ColorMatrix`, `sharpenPixels`) |
| Išsaugoti pakeitimus į failą | `vm.save()` → `renderEdits()` → `saveToGallery()` (MediaStore) |
| **(+2) Redagavimas su Gemini AI** | `GeminiClient.kt` → `editPhoto()`; mygtukas „AI“ ir `AiDialog` (`EditorScreen.kt`); `vm.editWithAi()` |
| API raktas | `local.properties` → `GEMINI_API_KEY` → `BuildConfig.GEMINI_API_KEY` (`app/build.gradle.kts`) |

## Svarbiausios idėjos

**Koordinatės.** Viskas (linijos, objektai, tekstas, rėmelis) saugoma *nuotraukos pikseliais*. Ekrane nuotrauka sumažinama (`scale`) ir centruojama (`offset`); piršto vieta perskaičiuojama `toImage()`. Todėl išsaugota nuotrauka atrodo lygiai kaip ekrane.

**Viena piešimo funkcija.** `drawEdits()` naudojama ir ekrane (`Canvas`), ir išsaugant (`CanvasDrawScope` ant `ImageBitmap`).

**AI redagavimas – 4 žingsniai** (`GeminiClient.editPhoto`):
1. Nuotrauka → JPEG → **Base64** tekstas.
2. **JSON** užklausa: `contents → parts → [ {text: nurodymas}, {inline_data: {mime_type, data: nuotrauka}} ]`.
3. **OkHttp** siunčia `POST` į `generativelanguage.googleapis.com/.../gemini-2.5-flash-image:generateContent`, raktas – antraštėje `x-goog-api-key`.
4. Atsakyme `candidates[0].content.parts[]` randame `inlineData.data` (Base64) → `BitmapFactory` → nauja nuotrauka redaktoriuje.

Visa tai vyksta **fone** (`viewModelScope.launch` + `Dispatchers.IO`), kol ekrane sukasi `CircularProgressIndicator`.

## Tikėtini klausimai

**Kuo skiriasi CameraX nuo kameros programos kvietimo?**
Su CameraX kamera valdoma mūsų programėlėje: patys rodome vaizdą (`Preview` → `PreviewView`) ir patys darome nuotrauką (`ImageCapture`). Kviečiant kitą programą (`ACTION_IMAGE_CAPTURE`) fotografuotų ji.

**Kas yra „use case“ CameraX?**
Ką darome su kamera: `Preview` – rodome vaizdą, `ImageCapture` – fotografuojame. Jie prijungiami `bindToLifecycle()`, todėl kamera pati išsijungia, kai programėlė paslepiama.

**Kodėl nuotrauka pasukama ir apverčiama?**
Kameros jutiklis pasuktas – `rotationDegrees` pasako kiek. Priekinė kamera ekrane rodo veidrodinį vaizdą, todėl nuotrauką apverčiame, kad atrodytų taip pat (`prepareCaptured`).

**Kaip veikia piešimas pirštu?**
`detectDragGestures`: `onDragStart` pradeda naują `Stroke`, `onDrag` prideda taškus, `drawPath` juos sujungia linija.

**Kaip objektas nuspalvinamas?**
Paveiksliukai balti; `ColorFilter.tint(spalva, BlendMode.Modulate)` padaugina baltą iš pasirinktos spalvos.

**Kaip veikia sepija / juodai balta?**
`ColorMatrix` – kiekvienas pikselis perskaičiuojamas: juodai balta – `setSaturation(0)`, sepija – rudo atspalvio matrica.

**Kaip veikia ryškinimas?**
3×3 branduolys: pikselis × 5 minus keturi kaimynai. Kraštai tampa ryškesni (`sharpenPixels`).

**Kaip nuotrauka siunčiama el. paštu?**
`stampAuthor` uždeda vardą, pavardę ir grupę; failas įrašomas į `cache/siuntimui`; `FileProvider` duoda `content://` nuorodą; `Intent.ACTION_SEND` su `EXTRA_STREAM` atidaro pašto programą su priedu.

**Kam reikalingas FileProvider?**
Kitos programos negali skaityti mūsų privačių failų. FileProvider suteikia laikiną leidimą (`FLAG_GRANT_READ_URI_PERMISSION`) konkrečiam failui.

**Kur išsaugoma nuotrauka?**
Galerijoje, aplanke `Pictures/FotoRedaktorius` per `MediaStore`.

**Kaip veikia AI redagavimas?**
Nuotrauką ir tekstinį nurodymą siunčiu į Gemini API per HTTP (OkHttp). Nuotrauka siunčiama Base64 tekstu JSON užklausoje. Gemini grąžina naują nuotrauką taip pat Base64 tekstu – ją atkoduoju ir parodau redaktoriuje.

**Kas yra Base64?**
Būdas paversti baitus (nuotrauką) paprastu tekstu, kad juos būtų galima įdėti į JSON.

**Kodėl korutina (`viewModelScope.launch`)?**
AI atsako per kelias ar keliolika sekundžių. Jei lauktume pagrindinėje gijoje, ekranas užstrigtų. Korutina laukia fone (`Dispatchers.IO`).

**Kur laikomas API raktas ir kodėl ne kode?**
Faile `local.properties`, kuris neįkeliamas į GitHub. Gradle jį įdeda į `BuildConfig.GEMINI_API_KEY`. Jei raktas būtų kode, jį pamatytų visi GitHub'e.

**Kodėl rodo „quota“ klaidą?**
Užklausa pasiekia Google serverį – vadinasi, raktas, internetas ir JSON užklausa veikia. Tačiau Gemini nuotraukų modeliui (`gemini-2.5-flash-image`) nemokamame plane suteikiamas 0 užklausų limitas, todėl Google atsako klaida. Įjungus mokamą planą (Google Cloud bandomieji kreditai) tas pats kodas grąžintų paredaguotą nuotrauką – jį tikrina unit testai `imageIsFoundAfterTextPart` ir kiti.

**Kas nutinka, jei AI nepavyksta?**
`try / catch` pagauna klaidą ir parodo `Toast` su priežastimi (pvz. neteisingas raktas – tekstas iš atsakymo `error.message`).

## Unit testai

`EditorLogicTest.kt` – 7 testai: ryškinimas, elemento suradimas po pirštu, Gemini užklausos JSON, nuotraukos ir klaidos radimas atsakyme.

## Ekrano nuotraukos

| Peržiūra | Redaktorius | Siunčiama el. paštu |
| --- | --- | --- |
| ![](ekranai/1_perziura.png) | ![](ekranai/2_redaktorius.png) | ![](ekranai/3_siunciama.jpg) |

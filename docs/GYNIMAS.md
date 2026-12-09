# FotoRedaktorius – gynimo gidas

## Failai

```
app/src/main/java/lt/vilniustech/fotoredaktorius/
├── MainActivity.kt          ← pradžia; App() rodo vieną iš 3 ekranų
├── PhotoViewModel.kt        ← visa būsena ir veiksmai (ekranai, redaktorius, AI)
├── PhotoFiles.kt            ← išsaugojimas galerijoje, siuntimas el. paštu, vardo užrašas
├── ai/AiClient.kt           ← nuotraukos redagavimas su AI (Cloudflare Workers AI, HTTP)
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
| **(+2) Redagavimas su generatyviniu AI** | `AiClient.kt` → `editPhoto()`; mygtukas „AI“ ir `AiDialog` (`EditorScreen.kt`); `vm.editWithAi()` |
| API raktas | `local.properties` → `CLOUDFLARE_ACCOUNT_ID`, `CLOUDFLARE_API_TOKEN` → `BuildConfig` (`app/build.gradle.kts`) |

## Svarbiausios idėjos

**Koordinatės.** Viskas (linijos, objektai, tekstas, rėmelis) saugoma *nuotraukos pikseliais*. Ekrane nuotrauka sumažinama (`scale`) ir centruojama (`offset`); piršto vieta perskaičiuojama `toImage()`. Todėl išsaugota nuotrauka atrodo lygiai kaip ekrane.

**Viena piešimo funkcija.** `drawEdits()` naudojama ir ekrane (`Canvas`), ir išsaugant (`CanvasDrawScope` ant `ImageBitmap`).

**AI redagavimas – 4 žingsniai** (`AiClient.editPhoto`):
1. Nuotrauka sumažinama iki 512 px ir paverčiama **JPEG** baitais.
2. **multipart/form-data** užklausa: laukas `prompt` (nurodymas) ir failas `input_image_0` (nuotrauka), dar `width`, `height`.
3. **OkHttp** siunčia `POST` į `api.cloudflare.com/client/v4/accounts/{ID}/ai/run/@cf/black-forest-labs/flux-2-klein-4b`, raktas – antraštėje `Authorization: Bearer ...`.
4. Atsakymas – JSON `{ "result": { "image": "<Base64>" } }` → atkoduojame → `BitmapFactory` → nauja nuotrauka redaktoriuje.

Servisas – **Cloudflare Workers AI** (nemokamai 10 000 „neuronų“ per dieną ≈ 80 redagavimų). Užduotis leidžia „Gemini AI arba kitą jums prieinamą generative AI servisą“; Gemini nuotraukų modelis nemokamame plane turi 0 limitą.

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
Nuotrauką ir tekstinį nurodymą siunčiu į Cloudflare Workers AI (modelis FLUX.2 [klein]) per HTTP (OkHttp), kaip multipart formą. AI grąžina naują nuotrauką Base64 tekstu JSON atsakyme – ją atkoduoju ir parodau redaktoriuje.

**Kodėl ne Gemini?**
Pradžioje naudojau Gemini, bet jo nuotraukų modelis nemokamame plane turi 0 užklausų limitą. Užduotis leidžia ir kitą servisą, o Cloudflare Workers AI turi nemokamą dienos limitą be kortelės.

**Kas yra multipart/form-data?**
Užklausos formatas, kuriame vienu metu siunčiami tekstiniai laukai ir failai – kaip naršyklės forma su failo įkėlimu.

**Kas yra Base64?**
Būdas paversti baitus (nuotrauką) paprastu tekstu, kad juos būtų galima įdėti į JSON. AI atsakyme nuotrauka ateina būtent taip.

**Kodėl korutina (`viewModelScope.launch`)?**
AI atsako per kelias ar keliolika sekundžių. Jei lauktume pagrindinėje gijoje, ekranas užstrigtų. Korutina laukia fone (`Dispatchers.IO`).

**Kur laikomas API raktas ir kodėl ne kode?**
Faile `local.properties`, kuris neįkeliamas į GitHub. Gradle jį įdeda į `BuildConfig.CLOUDFLARE_API_TOKEN`. Jei raktas būtų kode, jį pamatytų visi GitHub'e.

**Kas nutinka, jei AI nepavyksta?**
`try / catch` pagauna klaidą ir parodo `Toast` su priežastimi (pvz. neteisingas raktas – tekstas iš atsakymo `errors[0].message`).

## Unit testai

`EditorLogicTest.kt` – 6 testai: ryškinimas, elemento suradimas po pirštu, nuotraukos ir klaidos radimas AI atsakyme.

## Ekrano nuotraukos

| Peržiūra | Redaktorius | Siunčiama el. paštu |
| --- | --- | --- |
| ![](ekranai/1_perziura.png) | ![](ekranai/2_redaktorius.png) | ![](ekranai/3_siunciama.jpg) |

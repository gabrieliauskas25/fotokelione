# FotoRedaktorius – gynimo gidas

## Failai

```
app/src/main/java/lt/vilniustech/fotoredaktorius/
├── MainActivity.kt          ← pradžia; App() rodo vieną iš 4 ekranų
├── PhotoViewModel.kt        ← visa būsena ir veiksmai (ekranai, redaktorius, istorija)
├── PhotoFiles.kt            ← išsaugojimas galerijoje, siuntimas el. paštu, vardo užrašas
├── camera/CameraScreen.kt   ← kamera (CameraX) ir peržiūra (ReviewScreen)
├── editor/
│   ├── EditorState.kt       ← kas uždėta ant nuotraukos + UNDO/REDO (EditHistory)
│   ├── Drawing.kt           ← kaip viskas nupiešiama (ekrane ir išsaugant)
│   ├── Filters.kt           ← filtrai: juodai balta, sepija, ryškinimas
│   └── EditorScreen.kt      ← redaktoriaus ekranas ir įrankiai
└── history/
    ├── PhotoHistory.kt      ← istorijos saugojimas (SharedPreferences, JSON)
    └── HistoryScreen.kt     ← istorijos ekranas su ★
res/drawable-nodpi/          ← objektų paveiksliukai: akiniai, triusio_ausys, karuna, usai
res/xml/file_paths.xml       ← FileProvider aplankas siuntimui
```

**Ekranų tvarka:** `CAMERA → REVIEW → EDITOR` (+ `HISTORY`). Kuris rodomas – `vm.screen` (`PhotoViewModel`).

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
| **(+1) Undo / redo** | `EditHistory` (`EditorState.kt`): `past`, `present`, `future` |
| **(+1) Istorija su ★** | `PhotoHistory.kt`, `HistoryScreen.kt`, `vm.toggleFavorite()` |

## Svarbiausios idėjos

**Koordinatės.** Viskas (linijos, objektai, tekstas, rėmelis) saugoma *nuotraukos pikseliais*. Ekrane nuotrauka sumažinama (`scale`) ir centruojama (`offset`); piršto vieta perskaičiuojama `toImage()`. Todėl išsaugota nuotrauka atrodo lygiai kaip ekrane.

**Viena piešimo funkcija.** `drawEdits()` naudojama ir ekrane (`Canvas`), ir išsaugant (`CanvasDrawScope` ant `ImageBitmap`).

**Undo / redo.** Kiekvienas pakeitimas – nauja `EditorState`. `commit()` deda seną būseną į `past`. `undo()` paima paskutinę iš `past`, o dabartinę deda į `future`; `redo()` – atvirkščiai. Kol pirštas tempia, keičiama tik `present` (`replace`), o pabaigoje visas tempimas tampa vienu žingsniu (`commitFrom`).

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
Galerijoje, aplanke `Pictures/FotoRedaktorius` per `MediaStore`. Nuoroda (`Uri`) įrašoma į istoriją.

**Kaip saugoma istorija?**
`SharedPreferences`, JSON tekstu: nuoroda, laikas, ar ★. Miniatiūros rodomos per Coil (`AsyncImage`).

## Unit testai

`EditorLogicTest.kt` – 9 testai: undo / redo, tempimas kaip vienas žingsnis, ryškinimas, elemento suradimas po pirštu.

## Ekrano nuotraukos

| Peržiūra | Redaktorius | Po dviejų „undo“ | Siunčiama el. paštu |
| --- | --- | --- | --- |
| ![](ekranai/1_perziura.png) | ![](ekranai/2_redaktorius.png) | ![](ekranai/4_po_undo.png) | ![](ekranai/3_siunciama.jpg) |

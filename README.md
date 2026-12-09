# FotoRedaktorius

3 namų darbas – kameros ir nuotraukų redagavimo programėlė (Jetpack Compose + CameraX).

Autorius: Gabrielius Vaišvila, grupė MKDf-23/2, VILNIUS TECH.

> Ankstesnė programėlė „FotoKelionė“ (1–2 etapai) išsaugota šakoje
> [`backup-fotokelione-2-etapas`](https://github.com/gabrieliauskas25/fotokelione/tree/backup-fotokelione-2-etapas).

## Kaip veikia

1. **Kamera** – vaizdas rodomas programėlėje (CameraX), mygtuku fotografuojama, galima keisti priekinę / galinę kamerą.
2. **Peržiūra** – „Iš naujo“ arba „Patvirtinti“.
3. **Redaktorius**:
   - piešimas pirštu;
   - objektai (akiniai, triušio ausys, karūna, ūsai – paveiksliukų failai);
   - sveikinimo tekstas;
   - stilizuotas rėmelis (tempiamas, keičiamas dydis);
   - spalva ir linijos storis;
   - filtrai: juodai balta, sepija, ryškinimas;
   - **išsaugoti** į galeriją;
   - **siųsti el. paštu** – vardas, pavardė ir grupė uždedami automatiškai.
4. **Papildomi 2 balai – redagavimas su Gemini AI**: nuotrauka ir nurodymas (pvz. „uždėk raudoną nosį“) nusiunčiami į Gemini, atsiųsta nuotrauka parodoma redaktoriuje.

Gynimo gidas – **[docs/GYNIMAS.md](docs/GYNIMAS.md)**.

| Peržiūra | Redaktorius | Siunčiama nuotrauka |
| --- | --- | --- |
| ![](docs/ekranai/1_perziura.png) | ![](docs/ekranai/2_redaktorius.png) | ![](docs/ekranai/3_siunciama.jpg) |

## Paleidimas

1. Gaukite nemokamą Gemini API raktą: https://aistudio.google.com/apikey
2. Į projekto failą `local.properties` (jis neįkeliamas į GitHub) įrašykite eilutę:
   ```
   GEMINI_API_KEY=jūsų_raktas
   ```
3. Android Studio: **File → Sync Project with Gradle Files** ir paleiskite `app` **tikrame telefone** (emuliatoriuje kamera rodo dirbtinį vaizdą).
Unit testai: `./gradlew testDebugUnitTest`.

# Kaip gauti nemokamą AI raktą (Cloudflare Workers AI)

Kortelės nereikia. Nemokamai – apie 80 nuotraukų redagavimų per dieną.

## 1. Registracija
1. Eikite į **https://dash.cloudflare.com/sign-up** ir užsiregistruokite el. paštu.
2. Patvirtinkite el. paštą (ateis laiškas).

## 2. Paskyros ID (CLOUDFLARE_ACCOUNT_ID)
1. Prisijungę atidarykite **https://dash.cloudflare.com/**.
2. Kairėje meniu – **AI → Workers AI**.
3. Spauskite **Use REST API**. Ten matysite **Account ID** – nukopijuokite.

## 3. API raktas (CLOUDFLARE_API_TOKEN)
1. Tame pačiame **Use REST API** lange spauskite **Create a Workers AI API Token**.
2. Spauskite **Create API Token** (teisės jau parinktos: *Workers AI – Read, Edit*).
3. Nukopijuokite raktą – **jis parodomas tik vieną kartą**.

## 4. Įrašykite į projektą
Atidarykite failą `local.properties` (projekto šakniniame aplanke, ten jau yra `sdk.dir=...`) ir apačioje pridėkite:

```
CLOUDFLARE_ACCOUNT_ID=jūsų_account_id
CLOUDFLARE_API_TOKEN=jūsų_raktas
```

Išsaugokite (**Cmd + S**), tada **File → Sync Project with Gradle Files** ir ▶.

> `local.properties` į GitHub neįkeliamas – raktas lieka tik jūsų kompiuteryje.

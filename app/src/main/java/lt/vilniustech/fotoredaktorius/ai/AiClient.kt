package lt.vilniustech.fotoredaktorius.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * ============================================================================
 *  AiClient.kt – NUOTRAUKOS REDAGAVIMAS SU GENERATYVINIU AI
 * ============================================================================
 *  Servisas: Cloudflare Workers AI (nemokamas planas, be kortelės),
 *  modelis FLUX.2 [klein] – moka redaguoti nuotrauką pagal tekstą.
 *
 *  Kaip veikia:
 *   1. Nuotrauką sumažiname (iki 512 px) ir paverčiame JPEG baitais.
 *   2. Sudarome multipart/form-data užklausą: prompt (tekstas) + input_image_0 (nuotrauka).
 *   3. OkHttp išsiunčia POST užklausą (HTTPS), raktas – antraštėje Authorization: Bearer.
 *   4. Atsakymas – JSON: { "result": { "image": "<Base64>" } } → atkoduojame į nuotrauką.
 *
 *  Dokumentacija: https://developers.cloudflare.com/workers-ai/models/flux-2-klein-4b/
 * ============================================================================
 */
object AiClient {

    /** AI modelis. Jei neveiktų, galima pabandyti "@cf/black-forest-labs/flux-2-dev". */
    const val MODEL = "@cf/black-forest-labs/flux-2-klein-4b"

    /** Įvesties nuotrauka turi būti ne didesnė nei 512×512. */
    private const val INPUT_SIDE = 512

    /** Gautos nuotraukos didesnis kraštas. */
    private const val OUTPUT_SIDE = 768

    /** HTTP klientas. AI dirba ilgai, todėl laukiame iki 2 minučių. */
    private val http = OkHttpClient.Builder()
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    /**
     * Nusiunčia nuotrauką ir nurodymą, grąžina AI paredaguotą nuotrauką.
     * suspend + Dispatchers.IO – tinklo darbas vyksta fone, ekranas nestringa.
     */
    suspend fun editPhoto(photo: Bitmap, instruction: String, accountId: String, apiToken: String): Bitmap =
        withContext(Dispatchers.IO) {
            // 1. Nuotrauka → mažesnė → JPEG baitai
            val small = scaleTo(photo, INPUT_SIDE)
            val jpeg = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()

            // Gautos nuotraukos dydis – tokių pačių proporcijų kaip originalas (kartotinis 16)
            val ratio = OUTPUT_SIDE.toFloat() / max(photo.width, photo.height)
            val outWidth = roundTo16(photo.width * ratio)
            val outHeight = roundTo16(photo.height * ratio)

            // 2. multipart/form-data: tekstiniai laukai + nuotraukos failas
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("prompt", instruction)
                .addFormDataPart("input_image_0", "nuotrauka.jpg", jpeg.toRequestBody("image/jpeg".toMediaType()))
                .addFormDataPart("width", outWidth.toString())
                .addFormDataPart("height", outHeight.toString())
                .build()

            // 3. POST užklausa
            val request = Request.Builder()
                .url("https://api.cloudflare.com/client/v4/accounts/$accountId/ai/run/$MODEL")
                .header("Authorization", "Bearer $apiToken")
                .post(body)
                .build()

            http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException(errorMessage(text) ?: "Klaida ${response.code}")

                // 4. Atsakymas → Base64 → nuotrauka
                val imageBase64 = extractImageBase64(text) ?: throw IOException("AI negrąžino nuotraukos")
                val bytes = Base64.decode(imageBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IOException("Nepavyko atidaryti nuotraukos")
            }
        }

    /** Sumažina nuotrauką, kad didesnis kraštas būtų ne didesnis nei maxSide. */
    private fun scaleTo(photo: Bitmap, maxSide: Int): Bitmap {
        val scale = maxSide.toFloat() / max(photo.width, photo.height)
        if (scale >= 1f) return photo
        return Bitmap.createScaledBitmap(photo, (photo.width * scale).toInt(), (photo.height * scale).toInt(), true)
    }

    private fun roundTo16(value: Float): Int = ((value / 16).roundToInt() * 16).coerceIn(256, 1920)
}

/**
 * Iš atsakymo paima nuotrauką (Base64).
 * Cloudflare atsakymas: { "result": { "image": "..." }, "success": true }
 * Grąžina null, jei nuotraukos nėra.
 */
fun extractImageBase64(responseJson: String): String? = try {
    val json = JSONObject(responseJson)
    val result = json.optJSONObject("result") ?: json
    result.optString("image").takeIf { it.isNotEmpty() }
} catch (e: Exception) {
    null
}

/** Klaidos tekstas iš atsakymo: { "errors": [ { "message": "..." } ], "success": false } */
fun errorMessage(responseJson: String): String? = try {
    JSONObject(responseJson).optJSONArray("errors")?.optJSONObject(0)?.optString("message")?.takeIf { it.isNotEmpty() }
} catch (e: Exception) {
    null
}

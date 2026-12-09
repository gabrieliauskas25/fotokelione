package lt.vilniustech.fotoredaktorius.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.max

/*
 * ============================================================================
 *  GeminiClient.kt – NUOTRAUKOS REDAGAVIMAS SU GEMINI AI
 * ============================================================================
 *  Kaip veikia:
 *   1. Nuotrauką paverčiame JPEG ir užkoduojame Base64 tekstu.
 *   2. Sudarome JSON užklausą: nurodymas (tekstas) + nuotrauka.
 *   3. OkHttp išsiunčia POST užklausą į Gemini API (HTTPS).
 *   4. Atsakyme (JSON) randame naują nuotrauką (Base64) ir ją atkoduojame.
 *
 *  Dokumentacija: https://ai.google.dev/gemini-api/docs/image-generation
 *  („Image + Text-to-Image (Editing)“)
 * ============================================================================
 */
object GeminiClient {

    /** Gemini modelis, kuris moka redaguoti nuotraukas. */
    const val MODEL = "gemini-2.5-flash-image"

    private const val URL = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"

    /** HTTP klientas. AI dirba ilgai, todėl laukiame iki 2 minučių. */
    private val http = OkHttpClient.Builder()
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    /**
     * Nusiunčia nuotrauką ir nurodymą, grąžina AI paredaguotą nuotrauką.
     * suspend + Dispatchers.IO – tinklo darbas vyksta fone, ekranas nestringa.
     */
    suspend fun editPhoto(photo: Bitmap, instruction: String, apiKey: String): Bitmap = withContext(Dispatchers.IO) {
        // 1. Nuotrauka → JPEG → Base64 tekstas
        val jpeg = ByteArrayOutputStream().also { shrink(photo).compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        val photoBase64 = Base64.encodeToString(jpeg, Base64.NO_WRAP)

        // 2. Užklausos JSON
        val requestJson = buildRequestJson(instruction, photoBase64)

        // 3. POST užklausa. API raktas siunčiamas antraštėje x-goog-api-key.
        val request = Request.Builder()
            .url(URL)
            .header("x-goog-api-key", apiKey)
            .post(requestJson.toRequestBody("application/json".toMediaType()))
            .build()

        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException(errorMessage(body) ?: "Klaida ${response.code}")

            // 4. Atsakymas → Base64 → nuotrauka
            val imageBase64 = extractImageBase64(body) ?: throw IOException("AI negrąžino nuotraukos")
            val bytes = Base64.decode(imageBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IOException("Nepavyko atidaryti nuotraukos")
        }
    }

    /** Sumažina nuotrauką iki 1024 px – greičiau siunčiama ir pigiau. */
    private fun shrink(photo: Bitmap): Bitmap {
        val scale = 1024f / max(photo.width, photo.height)
        if (scale >= 1f) return photo
        return Bitmap.createScaledBitmap(photo, (photo.width * scale).toInt(), (photo.height * scale).toInt(), true)
    }
}

/**
 * Užklausos JSON:
 * { "contents": [ { "parts": [ { "text": "nurodymas" },
 *                              { "inline_data": { "mime_type": "image/jpeg", "data": "<base64>" } } ] } ] }
 */
fun buildRequestJson(instruction: String, photoBase64: String): String {
    val parts = JSONArray()
        .put(JSONObject().put("text", instruction))
        .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", photoBase64)))
    return JSONObject()
        .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
        .toString()
}

/**
 * Iš atsakymo paima nuotrauką (Base64).
 * Atsakymas: candidates[0].content.parts[] – tarp jų ieškome „inlineData“.
 * Grąžina null, jei nuotraukos nėra (pvz. AI atsakė tik tekstu).
 */
fun extractImageBase64(responseJson: String): String? {
    val candidates = JSONObject(responseJson).optJSONArray("candidates") ?: return null
    val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return null
    for (i in 0 until parts.length()) {
        val part = parts.getJSONObject(i)
        val data = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
        data?.optString("data")?.takeIf { it.isNotEmpty() }?.let { return it }
    }
    return null
}

/** Klaidos tekstas iš atsakymo: { "error": { "message": "..." } } */
fun errorMessage(responseJson: String): String? = try {
    JSONObject(responseJson).optJSONObject("error")?.optString("message")?.takeIf { it.isNotEmpty() }
} catch (e: Exception) {
    null
}

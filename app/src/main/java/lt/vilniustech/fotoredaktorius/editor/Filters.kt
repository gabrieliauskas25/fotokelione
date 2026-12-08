package lt.vilniustech.fotoredaktorius.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint

/*
 * ============================================================================
 *  Filters.kt – NUOTRAUKOS FILTRAI
 * ============================================================================
 *  Juodai balta ir sepija – spalvų matrica (ColorMatrix): kiekvienas pikselis
 *  perskaičiuojamas pagal formulę.
 *  Ryškinimas (sharpen) – 3×3 „branduolys“: pikselis sustiprinamas, o jo
 *  kaimynai atimami, todėl kraštai tampa ryškesni.
 * ============================================================================
 */

/** Grąžina NAUJĄ nuotrauką su pritaikytu filtru (originalas nekeičiamas). */
fun applyFilter(source: Bitmap, filter: PhotoFilter): Bitmap = when (filter) {
    PhotoFilter.NONE -> source
    PhotoFilter.GRAYSCALE -> withColorMatrix(source, ColorMatrix().apply { setSaturation(0f) })
    PhotoFilter.SEPIA -> withColorMatrix(source, ColorMatrix(SEPIA_MATRIX))
    PhotoFilter.SHARPEN -> sharpen(source)
}

/** Sepijos matrica: kiekviena nauja spalva = R, G, B mišinys (rudas atspalvis). */
private val SEPIA_MATRIX = floatArrayOf(
    0.393f, 0.769f, 0.189f, 0f, 0f,  // naujas raudonas
    0.349f, 0.686f, 0.168f, 0f, 0f,  // naujas žalias
    0.272f, 0.534f, 0.131f, 0f, 0f,  // naujas mėlynas
    0f, 0f, 0f, 1f, 0f,              // permatomumas nekinta
)

/** Nupiešia nuotrauką ant naujos per spalvų matricos filtrą. */
private fun withColorMatrix(source: Bitmap, matrix: ColorMatrix): Bitmap {
    val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) }
    Canvas(result).drawBitmap(source, 0f, 0f, paint)
    return result
}

/** Ryškinimas: paima pikselius, perskaičiuoja ir sukuria naują nuotrauką. */
private fun sharpen(source: Bitmap): Bitmap {
    val w = source.width
    val h = source.height
    val pixels = IntArray(w * h)
    source.getPixels(pixels, 0, w, 0, 0, w, h)
    val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    result.setPixels(sharpenPixels(pixels, w, h), 0, w, 0, 0, w, h)
    return result
}

/**
 * Ryškinimo branduolys:
 *    0 -1  0
 *   -1  5 -1
 *    0 -1  0
 * Naujas pikselis = 5 × pikselis − viršutinis − apatinis − kairys − dešinys.
 * Kraštiniai pikseliai paliekami tokie, kokie buvo.
 */
fun sharpenPixels(pixels: IntArray, w: Int, h: Int): IntArray {
    val out = pixels.copyOf()
    for (y in 1 until h - 1) {
        for (x in 1 until w - 1) {
            val i = y * w + x
            val c = pixels[i]
            val up = pixels[i - w]
            val down = pixels[i + w]
            val left = pixels[i - 1]
            val right = pixels[i + 1]
            // kiekvienam kanalui (R, G, B) atskirai; shift – kurie bitai yra tas kanalas
            fun channel(shift: Int): Int {
                val v = 5 * ((c shr shift) and 0xFF) -
                    ((up shr shift) and 0xFF) - ((down shr shift) and 0xFF) -
                    ((left shr shift) and 0xFF) - ((right shr shift) and 0xFF)
                return v.coerceIn(0, 255) // spalva turi likti 0..255 ribose
            }
            out[i] = (c and 0xFF000000.toInt()) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
        }
    }
    return out
}

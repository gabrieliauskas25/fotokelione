package lt.vilniustech.fotoredaktorius

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import kotlin.math.max

/*
 * ============================================================================
 *  PhotoFiles.kt – DARBAS SU NUOTRAUKŲ FAILAIS
 * ============================================================================
 *  prepareCaptured()  – pasuka / apverčia / sumažina ką tik padarytą nuotrauką
 *  saveToGallery()    – IŠSAUGO nuotrauką į telefono galeriją (MediaStore)
 *  stampAuthor()      – UŽDEDA vardą, pavardę, grupę ant nuotraukos apačios
 *  sendByEmail()      – SIUNČIA nuotrauką el. paštu (Intent.ACTION_SEND)
 *  loadFromUri()      – atidaro nuotrauką iš galerijos (istorijai)
 * ============================================================================
 */

const val AUTHOR_NAME = "Gabrielius"
const val AUTHOR_SURNAME = "Vaišvila"
const val AUTHOR_GROUP = "MKDf-23/2"
const val AUTHOR_EMAIL = "gabrieliusmhm25@gmail.com"

/** Didžiausias nuotraukos kraštas pikseliais – kad redaguoti būtų greita. */
private const val MAX_SIDE = 1600

/**
 * Kamera grąžina nuotrauką „pasuktą“ pagal jutiklį. Čia ją:
 *  1) pasukame rotationDegrees laipsnių;
 *  2) priekinės kameros nuotrauką apverčiame (kaip veidrodyje – kaip matėme ekrane);
 *  3) sumažiname iki MAX_SIDE.
 */
fun prepareCaptured(source: Bitmap, rotationDegrees: Int, mirror: Boolean): Bitmap {
    val scale = MAX_SIDE.toFloat() / max(source.width, source.height)
    val matrix = Matrix().apply {
        postRotate(rotationDegrees.toFloat())
        if (mirror) postScale(-1f, 1f)
        if (scale < 1f) postScale(scale, scale)
    }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
}

/**
 * IŠSAUGO į galeriją (aplankas Pictures/FotoRedaktorius).
 * MediaStore – Android „nuotraukų katalogas“, iš kurio nuotraukas mato galerija.
 * Grąžina nuorodą (Uri) į išsaugotą failą arba null, jei nepavyko.
 */
fun saveToGallery(context: Context, bitmap: Bitmap): Uri? {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "FotoRedaktorius_${System.currentTimeMillis()}.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/FotoRedaktorius")
        put(MediaStore.Images.Media.IS_PENDING, 1) // kol rašome – galerija failo nerodo
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    values.clear()
    values.put(MediaStore.Images.Media.IS_PENDING, 0) // baigta – galerija jau gali rodyti
    resolver.update(uri, values, null, null)
    return uri
}

/** Uždeda juostą su „Vardas Pavardė · Grupė“ nuotraukos apačioje (naujoje kopijoje). */
fun stampAuthor(source: Bitmap): Bitmap {
    val result = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(result)
    val textSize = result.width * 0.045f
    val barHeight = textSize * 2f
    // permatoma tamsi juosta, kad baltas tekstas būtų įskaitomas ant bet kokios nuotraukos
    canvas.drawRect(
        0f, result.height - barHeight, result.width.toFloat(), result.height.toFloat(),
        Paint().apply { color = android.graphics.Color.argb(140, 0, 0, 0) },
    )
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        this.textSize = textSize
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    canvas.drawText(
        "$AUTHOR_NAME $AUTHOR_SURNAME · $AUTHOR_GROUP",
        result.width / 2f, result.height - barHeight / 2 + textSize / 3, paint,
    )
    return result
}

/**
 * SIUNČIA el. paštu:
 *  1) uždeda vardą, pavardę, grupę (stampAuthor);
 *  2) įrašo failą į cache/siuntimui/;
 *  3) FileProvider duoda saugią nuorodą (content://), kurią gali skaityti pašto programa;
 *  4) Intent.ACTION_SEND su priedu EXTRA_STREAM atidaro pašto programą.
 */
fun sendByEmail(context: Context, edited: Bitmap) {
    val stamped = stampAuthor(edited)
    val dir = File(context.cacheDir, "siuntimui").apply { mkdirs() }
    val file = File(dir, "nuotrauka.jpg")
    file.outputStream().use { stamped.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_EMAIL, arrayOf(AUTHOR_EMAIL))
        putExtra(Intent.EXTRA_SUBJECT, "Nuotrauka iš FotoRedaktoriaus")
        putExtra(Intent.EXTRA_TEXT, "Siunčiu nuotrauką.\n$AUTHOR_NAME $AUTHOR_SURNAME, $AUTHOR_GROUP")
        putExtra(Intent.EXTRA_STREAM, uri)                 // PRIEDAS – nuotrauka
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)    // leidžiame pašto programai skaityti failą
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Siųsti el. paštu"))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "Nerasta el. pašto programa", Toast.LENGTH_SHORT).show()
    }
}

/** Atidaro nuotrauką iš galerijos (pvz. iš istorijos) ir ją sumažina. */
fun loadFromUri(context: Context, uri: Uri): Bitmap? = try {
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    val bitmap = ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE // kad galėtume skaityti pikselius
    }
    prepareCaptured(bitmap, rotationDegrees = 0, mirror = false)
} catch (e: Exception) {
    null
}

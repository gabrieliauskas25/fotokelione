package lt.vilniustech.fotoredaktorius.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

/*
 * ============================================================================
 *  Drawing.kt – KAIP NUPIEŠIAMI PAKEITIMAI
 * ============================================================================
 *  drawEdits()   – nupiešia linijas, objektus, tekstus ir rėmelį.
 *                  Ta pati funkcija naudojama DVIEM atvejais:
 *                    1) ekrane (EditorScreen) – Canvas su sumažinimu;
 *                    2) išsaugant (renderEdits) – ant pilno dydžio nuotraukos.
 *                  Todėl išsaugota nuotrauka atrodo lygiai taip, kaip ekrane.
 *  renderEdits() – sukuria galutinę nuotrauką (Bitmap) su visais pakeitimais.
 *  Stickers      – objektų paveiksliukai, užkraunami iš failų.
 * ============================================================================
 */

/** Objektų paveiksliukai (užkraunami vieną kartą ir prisimenami). */
object Stickers {
    private var cache: Map<StickerType, ImageBitmap>? = null

    fun load(context: Context): Map<StickerType, ImageBitmap> = cache ?: StickerType.entries
        .associateWith { BitmapFactory.decodeResource(context.resources, it.res).asImageBitmap() }
        .also { cache = it }
}

/** Paveiksliuko aukščio ir pločio santykis (akiniai platūs, ausys aukštos). */
fun Map<StickerType, ImageBitmap>.heightRatio(type: StickerType): Float =
    getValue(type).let { it.height.toFloat() / it.width }

/**
 * Nupiešia visus pakeitimus. Koordinatės – nuotraukos pikseliais.
 * selection – pažymėtas elementas (ekrane apvedamas brūkšnine linija; išsaugant – null).
 */
fun DrawScope.drawEdits(
    state: EditorState,
    stickers: Map<StickerType, ImageBitmap>,
    textMeasurer: TextMeasurer,
    selection: Selection? = null,
    selectionStroke: Float = 3f,
) {
    // 1. LINIJOS (piešimas pirštu)
    state.strokes.forEach { stroke ->
        if (stroke.points.size == 1) {
            // vienas paspaudimas – taškas
            drawCircle(stroke.color, radius = stroke.width / 2, center = stroke.points.first())
        } else {
            val path = Path().apply {
                moveTo(stroke.points.first().x, stroke.points.first().y)
                stroke.points.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(path, stroke.color, style = StrokeStyle(stroke.width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }

    // 2. OBJEKTAI (akiniai, ausys...). BlendMode.Modulate „nudažo“ baltą paveiksliuką pasirinkta spalva.
    state.stickers.forEach { item ->
        val image = stickers.getValue(item.type)
        val bounds = stickerBounds(item, stickers.heightRatio(item.type))
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, image.height),
            dstOffset = IntOffset(bounds.left.toInt(), bounds.top.toInt()),
            dstSize = IntSize(bounds.width.toInt(), bounds.height.toInt()),
            colorFilter = ColorFilter.tint(item.color, BlendMode.Modulate),
        )
    }

    // 3. TEKSTAI. Density(1f) – kad raidžių dydis būtų nuotraukos pikseliais.
    state.texts.forEach { item ->
        val layout = textMeasurer.measure(
            text = AnnotatedString(item.text),
            style = TextStyle(
                color = item.color,
                fontSize = item.size.sp,
                fontWeight = FontWeight.Bold,
                shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(item.size * 0.05f, item.size * 0.05f), item.size * 0.1f),
            ),
            density = Density(1f),
        )
        drawText(
            layout,
            topLeft = Offset(item.center.x - layout.size.width / 2f, item.center.y - layout.size.height / 2f),
        )
    }

    // 4. RĖMELIS: išorinė linija, vidinė plona linija ir taškai kampuose
    state.frame?.let { frame ->
        val r = frame.rect
        val w = frame.lineWidth
        drawRect(frame.color, r.topLeft, r.size, style = StrokeStyle(w))
        val inset = w * 2f
        drawRect(
            frame.color,
            Offset(r.left + inset, r.top + inset),
            Size(r.width - inset * 2, r.height - inset * 2),
            style = StrokeStyle(w / 3),
        )
        listOf(r.topLeft, r.topRight, r.bottomLeft, r.bottomRight).forEach { corner ->
            drawCircle(frame.color, radius = w * 1.6f, center = corner)
        }
    }

    // 5. PAŽYMĖTAS ELEMENTAS – brūkšninis stačiakampis (tik ekrane)
    selection?.let { sel ->
        val rect = when (sel.kind) {
            ItemKind.STICKER -> state.stickers.getOrNull(sel.index)?.let { stickerBounds(it, stickers.heightRatio(it.type)) }
            ItemKind.TEXT -> state.texts.getOrNull(sel.index)?.let { textBounds(it) }
            ItemKind.FRAME -> state.frame?.rect
        } ?: return@let
        drawRect(
            Color.White, rect.topLeft, rect.size,
            style = StrokeStyle(selectionStroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(selectionStroke * 4, selectionStroke * 3))),
        )
    }
}

/**
 * Galutinė nuotrauka: nuotrauka (jau su filtru) + visi pakeitimai, pilnu dydžiu.
 * CanvasDrawScope leidžia naudoti tą pačią drawEdits() funkciją be ekrano.
 */
fun renderEdits(context: Context, base: Bitmap, state: EditorState): Bitmap {
    val result = ImageBitmap(base.width, base.height)
    val measurer = TextMeasurer(createFontFamilyResolver(context), Density(1f), LayoutDirection.Ltr)
    val stickers = Stickers.load(context)
    CanvasDrawScope().draw(
        Density(1f), LayoutDirection.Ltr, Canvas(result), Size(base.width.toFloat(), base.height.toFloat()),
    ) {
        drawImage(base.asImageBitmap())
        drawEdits(state, stickers, measurer)
    }
    return result.asAndroidBitmap()
}

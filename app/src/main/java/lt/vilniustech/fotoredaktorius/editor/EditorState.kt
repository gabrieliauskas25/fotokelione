package lt.vilniustech.fotoredaktorius.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import lt.vilniustech.fotoredaktorius.R

/*
 * ============================================================================
 *  EditorState.kt – KAS UŽDĖTA ANT NUOTRAUKOS (duomenys, be jokio UI)
 * ============================================================================
 *  Visos koordinatės ir dydžiai saugomi NUOTRAUKOS pikseliais (ne ekrano).
 *  Todėl tą patį galima nupiešti ir ekrane (sumažintą), ir išsaugant
 *  (pilno dydžio) – žr. Drawing.kt.
 *
 *  EditorState – „nuotrauka su visais pakeitimais“ viename objekte.
 *  EditHistory  – UNDO / REDO: praeities ir ateities būsenų sąrašai.
 * ============================================================================
 */

/** Filtrai, kuriuos galima pritaikyti nuotraukai (Filters.kt). */
enum class PhotoFilter(val label: String) {
    NONE("Be filtro"),
    GRAYSCALE("Juodai balta"),
    SEPIA("Sepija"),
    SHARPEN("Ryškinimas"),
}

/** Objektai (paveiksliukų failai res/drawable-nodpi/). */
enum class StickerType(val res: Int, val label: String) {
    GLASSES(R.drawable.akiniai, "Akiniai"),
    BUNNY_EARS(R.drawable.triusio_ausys, "Triušio ausys"),
    CROWN(R.drawable.karuna, "Karūna"),
    MUSTACHE(R.drawable.usai, "Ūsai"),
}

/** Viena pirštu nupiešta linija: taškai, spalva, storis. */
data class Stroke(val points: List<Offset>, val color: Color, val width: Float)

/** Uždėtas objektas: kur yra centras, koks plotis, kokia spalva. */
data class StickerItem(val type: StickerType, val center: Offset, val size: Float, val color: Color)

/** Sveikinimo tekstas: centras, raidžių dydis (px), spalva. */
data class TextItem(val text: String, val center: Offset, val size: Float, val color: Color)

/** Stilizuotas rėmelis: centras, plotis (aukštis = plotis × 1,25), spalva, linijos storis. */
data class FrameItem(val center: Offset, val size: Float, val color: Color, val lineWidth: Float) {
    val rect: Rect
        get() = Rect(
            center.x - size / 2, center.y - size * FRAME_RATIO / 2,
            center.x + size / 2, center.y + size * FRAME_RATIO / 2,
        )
}

const val FRAME_RATIO = 1.25f

/** Visa redagavimo būsena. `copy(...)` sukuria naują būseną su pakeitimu. */
data class EditorState(
    val filter: PhotoFilter = PhotoFilter.NONE,
    val strokes: List<Stroke> = emptyList(),
    val stickers: List<StickerItem> = emptyList(),
    val texts: List<TextItem> = emptyList(),
    val frame: FrameItem? = null,
)

/** Kuris elementas pažymėtas (jį galima tempti, keisti dydį ir spalvą). */
enum class ItemKind { STICKER, TEXT, FRAME }

data class Selection(val kind: ItemKind, val index: Int = 0)

// ---------------------------------------------------------------------------
// Elementų ribos – kad žinotume, ar pirštas paspaudė ant elemento
// ---------------------------------------------------------------------------

/** Objekto stačiakampis. heightRatio = paveiksliuko aukštis / plotis. */
fun stickerBounds(item: StickerItem, heightRatio: Float): Rect {
    val h = item.size * heightRatio
    return Rect(item.center.x - item.size / 2, item.center.y - h / 2, item.center.x + item.size / 2, item.center.y + h / 2)
}

/** Teksto stačiakampis (apytiksliai: raidė ≈ 0,6 dydžio pločio). */
fun textBounds(item: TextItem): Rect {
    val w = item.text.length * item.size * 0.6f
    val h = item.size * 1.3f
    return Rect(item.center.x - w / 2, item.center.y - h / 2, item.center.x + w / 2, item.center.y + h / 2)
}

/**
 * Suranda elementą po pirštu. Tikrinama nuo viršutinio (paskutinio pridėto):
 * tekstai → objektai → rėmelis. Grąžina null, jei nieko nėra.
 */
fun hitTest(state: EditorState, point: Offset, stickerRatio: (StickerType) -> Float): Selection? {
    state.texts.indices.reversed().forEach { i ->
        if (textBounds(state.texts[i]).contains(point)) return Selection(ItemKind.TEXT, i)
    }
    state.stickers.indices.reversed().forEach { i ->
        val s = state.stickers[i]
        if (stickerBounds(s, stickerRatio(s.type)).contains(point)) return Selection(ItemKind.STICKER, i)
    }
    state.frame?.let { if (it.rect.contains(point)) return Selection(ItemKind.FRAME) }
    return null
}

// ---------------------------------------------------------------------------
// UNDO / REDO
// ---------------------------------------------------------------------------

/**
 * Redagavimo istorija.
 *  past    – ankstesnės būsenos (UNDO grąžina paskutinę iš jų)
 *  present – dabartinė būsena (ji rodoma ekrane)
 *  future  – atšauktos būsenos (REDO jas grąžina)
 */
data class EditHistory(
    val past: List<EditorState> = emptyList(),
    val present: EditorState = EditorState(),
    val future: List<EditorState> = emptyList(),
) {
    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    /** Naujas žingsnis: dabartinė būsena nukeliauja į praeitį, ateitis išvaloma. */
    fun commit(newState: EditorState): EditHistory =
        if (newState == present) this else EditHistory(past + present, newState, emptyList())

    /** Pakeičia būseną NEKURIANT žingsnio (pvz. kol pirštas dar tempia). */
    fun replace(newState: EditorState): EditHistory = copy(present = newState)

    /** Užbaigia tempimą: visas tempimas tampa VIENU undo žingsniu. */
    fun commitFrom(startState: EditorState): EditHistory =
        if (startState == present) this else EditHistory(past + startState, present, emptyList())

    fun undo(): EditHistory =
        if (!canUndo) this else EditHistory(past.dropLast(1), past.last(), listOf(present) + future)

    fun redo(): EditHistory =
        if (!canRedo) this else EditHistory(past + present, future.first(), future.drop(1))
}

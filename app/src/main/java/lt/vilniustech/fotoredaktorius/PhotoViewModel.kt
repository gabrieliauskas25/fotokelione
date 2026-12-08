package lt.vilniustech.fotoredaktorius

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import lt.vilniustech.fotoredaktorius.editor.EditHistory
import lt.vilniustech.fotoredaktorius.editor.EditorState
import lt.vilniustech.fotoredaktorius.editor.FrameItem
import lt.vilniustech.fotoredaktorius.editor.ItemKind
import lt.vilniustech.fotoredaktorius.editor.PhotoFilter
import lt.vilniustech.fotoredaktorius.editor.Selection
import lt.vilniustech.fotoredaktorius.editor.StickerItem
import lt.vilniustech.fotoredaktorius.editor.StickerType
import lt.vilniustech.fotoredaktorius.editor.Stickers
import lt.vilniustech.fotoredaktorius.editor.Stroke
import lt.vilniustech.fotoredaktorius.editor.TextItem
import lt.vilniustech.fotoredaktorius.editor.applyFilter
import lt.vilniustech.fotoredaktorius.editor.heightRatio
import lt.vilniustech.fotoredaktorius.editor.hitTest
import lt.vilniustech.fotoredaktorius.editor.renderEdits
import lt.vilniustech.fotoredaktorius.history.HistoryItem
import lt.vilniustech.fotoredaktorius.history.PhotoHistoryStore

/*
 * ============================================================================
 *  PhotoViewModel.kt – PROGRAMĖLĖS BŪSENA IR VEIKSMAI
 * ============================================================================
 *  screen   – kuris ekranas rodomas: KAMERA → PERŽIŪRA → REDAKTORIUS (+ ISTORIJA)
 *  photo    – padaryta nuotrauka (originalas, be pakeitimų)
 *  edits    – EditHistory: dabartiniai pakeitimai + UNDO / REDO istorija
 *  tool, color, lineWidth, selection – redaktoriaus įrankiai
 *  history  – išsaugotų nuotraukų sąrašas (istorijos ekranui)
 * ============================================================================
 */

enum class Screen { CAMERA, REVIEW, EDITOR, HISTORY }

/** Redaktoriaus režimas: piešti pirštu arba tempti elementus. */
enum class Tool { DRAW, MOVE }

/** Spalvos, iš kurių renkasi vartotojas. */
val PALETTE = listOf(
    Color.White, Color.Black, Color(0xFFE53935), Color(0xFFFF9800),
    Color(0xFFFFEB3B), Color(0xFF43A047), Color(0xFF1E88E5), Color(0xFFD81B60),
)

class PhotoViewModel(application: Application) : AndroidViewModel(application) {

    private val context get() = getApplication<Application>()
    private val historyStore = PhotoHistoryStore(application)

    var screen by mutableStateOf(Screen.CAMERA)
        private set

    /** Padaryta nuotrauka (originalas). */
    var photo by mutableStateOf<Bitmap?>(null)
        private set

    // ---------------- REDAKTORIUS ----------------
    var edits by mutableStateOf(EditHistory())
        private set
    val state: EditorState get() = edits.present

    var tool by mutableStateOf(Tool.DRAW)
    var color by mutableStateOf(PALETTE[2])
        private set
    var lineWidth by mutableStateOf(12f)
        private set
    var selection by mutableStateOf<Selection?>(null)
        private set

    /** Būsena tempimo pradžioje – kad visas tempimas būtų VIENAS undo žingsnis. */
    private var dragStart: EditorState? = null

    /** Jau pritaikytų filtrų nuotraukos (kad neskaičiuotume iš naujo). */
    private val filterCache = mutableMapOf<PhotoFilter, Bitmap>()

    // ---------------- ISTORIJA ----------------
    val history = mutableStateListOf<HistoryItem>().apply { addAll(historyStore.load()) }

    // =====================================================================
    // EKRANAI
    // =====================================================================

    /** Kamera padarė nuotrauką → rodome peržiūrą. */
    fun onCaptured(bitmap: Bitmap) {
        photo = bitmap
        screen = Screen.REVIEW
    }

    /** „Fotografuoti iš naujo“ / grįžti į kamerą. */
    fun backToCamera() {
        screen = Screen.CAMERA
    }

    /** „Patvirtinti“ → redaktorius su švariais pakeitimais. */
    fun confirmPhoto() {
        val bitmap = photo ?: return
        filterCache.clear()
        edits = EditHistory()
        selection = null
        lineWidth = bitmap.width * 0.01f
        tool = Tool.DRAW
        screen = Screen.EDITOR
    }

    fun openHistory() {
        screen = Screen.HISTORY
    }

    /** Atidaro nuotrauką iš istorijos redagavimui. */
    fun openFromHistory(item: HistoryItem) {
        val bitmap = loadFromUri(context, Uri.parse(item.uri))
        if (bitmap == null) {
            Toast.makeText(context, "Nuotrauka nerasta", Toast.LENGTH_SHORT).show()
            return
        }
        photo = bitmap
        confirmPhoto()
    }

    // =====================================================================
    // NUOTRAUKA SU FILTRU
    // =====================================================================

    /** Nuotrauka su dabartiniu filtru (skaičiuojama vieną kartą kiekvienam filtrui). */
    fun filteredPhoto(): Bitmap? {
        val bitmap = photo ?: return null
        return filterCache.getOrPut(state.filter) { applyFilter(bitmap, state.filter) }
    }

    private val imageWidth: Float get() = photo?.width?.toFloat() ?: 1000f
    private val imageCenter: Offset get() = photo?.let { Offset(it.width / 2f, it.height / 2f) } ?: Offset.Zero

    // =====================================================================
    // UNDO / REDO
    // =====================================================================

    private fun commit(newState: EditorState) {
        edits = edits.commit(newState)
    }

    fun undo() {
        edits = edits.undo()
        selection = null
    }

    fun redo() {
        edits = edits.redo()
        selection = null
    }

    // =====================================================================
    // ĮRANKIAI: objektas, tekstas, rėmelis, filtras
    // =====================================================================

    fun addSticker(type: StickerType) {
        val item = StickerItem(type, imageCenter, imageWidth * 0.5f, color)
        commit(state.copy(stickers = state.stickers + item))
        selection = Selection(ItemKind.STICKER, state.stickers.lastIndex)
        tool = Tool.MOVE // iškart galima tempti
    }

    fun addText(text: String) {
        if (text.isBlank()) return
        val item = TextItem(text.trim(), imageCenter, imageWidth * 0.09f, color)
        commit(state.copy(texts = state.texts + item))
        selection = Selection(ItemKind.TEXT, state.texts.lastIndex)
        tool = Tool.MOVE
    }

    /** Uždeda rėmelį arba jį nuima, jei jau yra. */
    fun toggleFrame() {
        if (state.frame != null) {
            commit(state.copy(frame = null))
            selection = null
        } else {
            commit(state.copy(frame = FrameItem(imageCenter, imageWidth * 0.75f, color, lineWidth)))
            selection = Selection(ItemKind.FRAME)
            tool = Tool.MOVE
        }
    }

    fun setFilter(filter: PhotoFilter) = commit(state.copy(filter = filter))

    /** Ištrina pažymėtą elementą. */
    fun deleteSelected() {
        val sel = selection ?: return
        commit(
            when (sel.kind) {
                ItemKind.STICKER -> state.copy(stickers = state.stickers.filterIndexed { i, _ -> i != sel.index })
                ItemKind.TEXT -> state.copy(texts = state.texts.filterIndexed { i, _ -> i != sel.index })
                ItemKind.FRAME -> state.copy(frame = null)
            },
        )
        selection = null
    }

    // =====================================================================
    // SPALVA, STORIS, DYDIS
    // =====================================================================

    /** Nauja spalva: naujiems elementams IR pažymėtam elementui. */
    fun chooseColor(newColor: Color) {
        color = newColor
        selection?.let { commit(updateSelected(state, it) { item -> item.withColor(newColor) }) }
    }

    /** Linijos storis (0..1): piešimui ir pažymėtam rėmeliui. */
    val lineWidthFraction: Float get() = ((lineWidth / imageWidth - 0.003f) / 0.037f).coerceIn(0f, 1f)

    fun setLineWidthFraction(fraction: Float) {
        lineWidth = imageWidth * (0.003f + 0.037f * fraction)
        val frame = state.frame
        if (selection?.kind == ItemKind.FRAME && frame != null) {
            edits = edits.replace(state.copy(frame = frame.copy(lineWidth = lineWidth)))
        }
    }

    /** Pažymėto elemento dydis (0..1). Kiekvienam tipui – savo ribos. */
    val sizeFraction: Float
        get() {
            val sel = selection ?: return 0.5f
            val (min, max) = sizeRange(sel.kind)
            val size = when (sel.kind) {
                ItemKind.STICKER -> state.stickers.getOrNull(sel.index)?.size
                ItemKind.TEXT -> state.texts.getOrNull(sel.index)?.size
                ItemKind.FRAME -> state.frame?.size
            } ?: return 0.5f
            return ((size - min) / (max - min)).coerceIn(0f, 1f)
        }

    fun setSizeFraction(fraction: Float) {
        val sel = selection ?: return
        val (min, max) = sizeRange(sel.kind)
        val size = min + (max - min) * fraction
        edits = edits.replace(
            updateSelected(state, sel) { item ->
                when (item) {
                    is StickerItem -> item.copy(size = size)
                    is TextItem -> item.copy(size = size)
                    is FrameItem -> item.copy(size = size)
                    else -> item
                }
            },
        )
    }

    private fun sizeRange(kind: ItemKind): Pair<Float, Float> = when (kind) {
        ItemKind.STICKER -> imageWidth * 0.1f to imageWidth * 1.2f
        ItemKind.TEXT -> imageWidth * 0.03f to imageWidth * 0.2f
        ItemKind.FRAME -> imageWidth * 0.2f to imageWidth * 1.0f
    }

    /** Slankiklio pradžia ir pabaiga – visas slinkimas tampa vienu undo žingsniu. */
    fun startSliderChange() {
        if (dragStart == null) dragStart = state
    }

    fun endSliderChange() = finishDrag()

    // =====================================================================
    // PIRŠTAS ANT NUOTRAUKOS (koordinatės – nuotraukos pikseliais)
    // =====================================================================

    fun onTap(point: Offset) {
        if (tool == Tool.MOVE) selection = findItem(point)
    }

    fun onDragStart(point: Offset) {
        dragStart = state
        if (tool == Tool.DRAW) {
            // PIEŠIMAS: pradedame naują liniją
            edits = edits.replace(state.copy(strokes = state.strokes + Stroke(listOf(point), color, lineWidth)))
            selection = null
        } else {
            // TEMPIMAS: kurį elementą paėmė pirštas?
            selection = findItem(point)
            if (selection == null) dragStart = null
        }
    }

    fun onDrag(point: Offset, delta: Offset) {
        if (dragStart == null) return
        if (tool == Tool.DRAW) {
            // pridedame tašką prie paskutinės linijos
            val last = state.strokes.last()
            edits = edits.replace(state.copy(strokes = state.strokes.dropLast(1) + last.copy(points = last.points + point)))
        } else {
            val sel = selection ?: return
            edits = edits.replace(updateSelected(state, sel) { item -> item.movedBy(delta) })
        }
    }

    fun onDragEnd() = finishDrag()

    private fun finishDrag() {
        dragStart?.let { edits = edits.commitFrom(it) }
        dragStart = null
    }

    private fun findItem(point: Offset): Selection? {
        val stickers = Stickers.load(context)
        return hitTest(state, point) { stickers.heightRatio(it) }
    }

    // =====================================================================
    // IŠSAUGOJIMAS IR SIUNTIMAS
    // =====================================================================

    /** Galutinė nuotrauka su filtru ir visais pakeitimais. */
    private fun finalBitmap(): Bitmap? = filteredPhoto()?.let { renderEdits(context, it, state) }

    /** IŠSAUGO į galeriją ir prideda į istoriją. */
    fun save() {
        val bitmap = finalBitmap() ?: return
        val uri = saveToGallery(context, bitmap)
        if (uri == null) {
            Toast.makeText(context, "Nepavyko išsaugoti", Toast.LENGTH_SHORT).show()
            return
        }
        history.add(0, HistoryItem(uri.toString(), System.currentTimeMillis()))
        historyStore.save(history)
        Toast.makeText(context, "Išsaugota galerijoje", Toast.LENGTH_SHORT).show()
    }

    /** SIUNČIA el. paštu (vardas, pavardė, grupė uždedami automatiškai). */
    fun send(activityContext: android.content.Context) {
        val bitmap = finalBitmap() ?: return
        sendByEmail(activityContext, bitmap)
    }

    /** Pažymi / atžymi nuotrauką kaip patikusią. */
    fun toggleFavorite(item: HistoryItem) {
        val index = history.indexOf(item)
        if (index < 0) return
        history[index] = item.copy(favorite = !item.favorite)
        historyStore.save(history)
    }
}

// ---------------------------------------------------------------------------
// Pagalbinės funkcijos pažymėtam elementui keisti
// ---------------------------------------------------------------------------

private fun Any.movedBy(delta: Offset): Any = when (this) {
    is StickerItem -> copy(center = center + delta)
    is TextItem -> copy(center = center + delta)
    is FrameItem -> copy(center = center + delta)
    else -> this
}

private fun Any.withColor(color: Color): Any = when (this) {
    is StickerItem -> copy(color = color)
    is TextItem -> copy(color = color)
    is FrameItem -> copy(color = color)
    else -> this
}

/** Pakeičia pažymėtą elementą funkcija change ir grąžina naują būseną. */
private fun updateSelected(state: EditorState, sel: Selection, change: (Any) -> Any): EditorState = when (sel.kind) {
    ItemKind.STICKER -> state.copy(
        stickers = state.stickers.mapIndexed { i, s -> if (i == sel.index) change(s) as StickerItem else s },
    )
    ItemKind.TEXT -> state.copy(
        texts = state.texts.mapIndexed { i, t -> if (i == sel.index) change(t) as TextItem else t },
    )
    ItemKind.FRAME -> state.copy(frame = state.frame?.let { change(it) as FrameItem })
}

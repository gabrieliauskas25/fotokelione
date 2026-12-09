package lt.vilniustech.fotoredaktorius

import android.app.Application
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import lt.vilniustech.fotoredaktorius.ai.AiClient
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

/*
 * ============================================================================
 *  PhotoViewModel.kt – PROGRAMĖLĖS BŪSENA IR VEIKSMAI
 * ============================================================================
 *  screen   – kuris ekranas rodomas: KAMERA → PERŽIŪRA → REDAKTORIUS
 *  photo    – nuotrauka (iš kameros arba jau paredaguota AI)
 *  state    – kas uždėta ant nuotraukos (EditorState)
 *  tool, color, lineWidth, selection – redaktoriaus įrankiai
 *  aiBusy   – ar šiuo metu laukiame atsakymo iš AI (Cloudflare Workers AI)
 * ============================================================================
 */

enum class Screen { CAMERA, REVIEW, EDITOR }

/** Redaktoriaus režimas: piešti pirštu arba tempti elementus. */
enum class Tool { DRAW, MOVE }

/** Spalvos, iš kurių renkasi vartotojas. */
val PALETTE = listOf(
    Color.White, Color.Black, Color(0xFFE53935), Color(0xFFFF9800),
    Color(0xFFFFEB3B), Color(0xFF43A047), Color(0xFF1E88E5), Color(0xFFD81B60),
)

class PhotoViewModel(application: Application) : AndroidViewModel(application) {

    private val context get() = getApplication<Application>()

    var screen by mutableStateOf(Screen.CAMERA)
        private set

    /** Nuotrauka (originalas – be filtro ir be uždėtų elementų). */
    var photo by mutableStateOf<Bitmap?>(null)
        private set

    // ---------------- REDAKTORIUS ----------------
    var state by mutableStateOf(EditorState())
        private set

    var tool by mutableStateOf(Tool.DRAW)
    var color by mutableStateOf(PALETTE[2])
        private set
    var lineWidth by mutableStateOf(12f)
        private set
    var selection by mutableStateOf<Selection?>(null)
        private set

    /** Ar pirštas šiuo metu tempia (piešia arba perkelia). */
    private var dragging = false

    /** Jau pritaikytų filtrų nuotraukos (kad neskaičiuotume iš naujo). */
    private val filterCache = mutableMapOf<PhotoFilter, Bitmap>()

    // ---------------- AI ----------------
    var aiBusy by mutableStateOf(false)
        private set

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
        startEditing(bitmap)
        tool = Tool.DRAW
        screen = Screen.EDITOR
    }

    /** Nauja nuotrauka redaktoriuje: išvalome filtrus ir uždėtus elementus. */
    private fun startEditing(bitmap: Bitmap) {
        photo = bitmap
        filterCache.clear()
        state = EditorState()
        selection = null
        lineWidth = bitmap.width * 0.01f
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
    // ĮRANKIAI: objektas, tekstas, rėmelis, filtras
    // =====================================================================

    fun addSticker(type: StickerType) {
        state = state.copy(stickers = state.stickers + StickerItem(type, imageCenter, imageWidth * 0.5f, color))
        selection = Selection(ItemKind.STICKER, state.stickers.lastIndex)
        tool = Tool.MOVE // iškart galima tempti
    }

    fun addText(text: String) {
        if (text.isBlank()) return
        state = state.copy(texts = state.texts + TextItem(text.trim(), imageCenter, imageWidth * 0.09f, color))
        selection = Selection(ItemKind.TEXT, state.texts.lastIndex)
        tool = Tool.MOVE
    }

    /** Uždeda rėmelį arba jį nuima, jei jau yra. */
    fun toggleFrame() {
        if (state.frame != null) {
            state = state.copy(frame = null)
            selection = null
        } else {
            state = state.copy(frame = FrameItem(imageCenter, imageWidth * 0.75f, color, lineWidth))
            selection = Selection(ItemKind.FRAME)
            tool = Tool.MOVE
        }
    }

    fun setFilter(filter: PhotoFilter) {
        state = state.copy(filter = filter)
    }

    /** Ištrina pažymėtą elementą. */
    fun deleteSelected() {
        val sel = selection ?: return
        state = when (sel.kind) {
            ItemKind.STICKER -> state.copy(stickers = state.stickers.filterIndexed { i, _ -> i != sel.index })
            ItemKind.TEXT -> state.copy(texts = state.texts.filterIndexed { i, _ -> i != sel.index })
            ItemKind.FRAME -> state.copy(frame = null)
        }
        selection = null
    }

    // =====================================================================
    // SPALVA, STORIS, DYDIS
    // =====================================================================

    /** Nauja spalva: naujiems elementams IR pažymėtam elementui. */
    fun chooseColor(newColor: Color) {
        color = newColor
        selection?.let { state = updateSelected(state, it) { item -> item.withColor(newColor) } }
    }

    /** Linijos storis (0..1): piešimui ir pažymėtam rėmeliui. */
    val lineWidthFraction: Float get() = ((lineWidth / imageWidth - 0.003f) / 0.037f).coerceIn(0f, 1f)

    fun setLineWidthFraction(fraction: Float) {
        lineWidth = imageWidth * (0.003f + 0.037f * fraction)
        val frame = state.frame
        if (selection?.kind == ItemKind.FRAME && frame != null) {
            state = state.copy(frame = frame.copy(lineWidth = lineWidth))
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
        state = updateSelected(state, sel) { item ->
            when (item) {
                is StickerItem -> item.copy(size = size)
                is TextItem -> item.copy(size = size)
                is FrameItem -> item.copy(size = size)
                else -> item
            }
        }
    }

    private fun sizeRange(kind: ItemKind): Pair<Float, Float> = when (kind) {
        ItemKind.STICKER -> imageWidth * 0.1f to imageWidth * 1.2f
        ItemKind.TEXT -> imageWidth * 0.03f to imageWidth * 0.2f
        ItemKind.FRAME -> imageWidth * 0.2f to imageWidth * 1.0f
    }

    // =====================================================================
    // PIRŠTAS ANT NUOTRAUKOS (koordinatės – nuotraukos pikseliais)
    // =====================================================================

    fun onTap(point: Offset) {
        if (tool == Tool.MOVE) selection = findItem(point)
    }

    fun onDragStart(point: Offset) {
        if (tool == Tool.DRAW) {
            // PIEŠIMAS: pradedame naują liniją
            state = state.copy(strokes = state.strokes + Stroke(listOf(point), color, lineWidth))
            selection = null
            dragging = true
        } else {
            // TEMPIMAS: kurį elementą paėmė pirštas?
            selection = findItem(point)
            dragging = selection != null
        }
    }

    fun onDrag(point: Offset, delta: Offset) {
        if (!dragging) return
        if (tool == Tool.DRAW) {
            // pridedame tašką prie paskutinės linijos
            val last = state.strokes.last()
            state = state.copy(strokes = state.strokes.dropLast(1) + last.copy(points = last.points + point))
        } else {
            val sel = selection ?: return
            state = updateSelected(state, sel) { item -> item.movedBy(delta) }
        }
    }

    fun onDragEnd() {
        dragging = false
    }

    private fun findItem(point: Offset): Selection? {
        val stickers = Stickers.load(context)
        return hitTest(state, point) { stickers.heightRatio(it) }
    }

    // =====================================================================
    // AI REDAGAVIMAS (Cloudflare Workers AI, modelis FLUX.2)
    // =====================================================================

    /**
     * Nusiunčia nuotrauką (su visais pakeitimais) ir nurodymą į AI.
     * viewModelScope.launch – korutina: laukiame atsakymo fone, ekranas veikia.
     * Gauta nuotrauka tampa nauja nuotrauka redaktoriuje.
     */
    fun editWithAi(instruction: String) {
        val accountId = BuildConfig.CLOUDFLARE_ACCOUNT_ID
        val apiToken = BuildConfig.CLOUDFLARE_API_TOKEN
        if (accountId.isBlank() || apiToken.isBlank()) {
            Toast.makeText(context, "Įrašykite CLOUDFLARE_ACCOUNT_ID ir CLOUDFLARE_API_TOKEN į local.properties", Toast.LENGTH_LONG).show()
            return
        }
        val current = finalBitmap() ?: return
        viewModelScope.launch {
            aiBusy = true
            try {
                val result = AiClient.editPhoto(current, instruction, accountId, apiToken)
                startEditing(result) // parodome AI atsiųstą nuotrauką
                Toast.makeText(context, "AI nuotrauka paruošta", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "AI klaida: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                aiBusy = false
            }
        }
    }

    // =====================================================================
    // IŠSAUGOJIMAS IR SIUNTIMAS
    // =====================================================================

    /** Galutinė nuotrauka su filtru ir visais pakeitimais. */
    private fun finalBitmap(): Bitmap? = filteredPhoto()?.let { renderEdits(context, it, state) }

    /** IŠSAUGO į galeriją. */
    fun save() {
        val bitmap = finalBitmap() ?: return
        val uri = saveToGallery(context, bitmap)
        Toast.makeText(context, if (uri != null) "Išsaugota galerijoje" else "Nepavyko išsaugoti", Toast.LENGTH_SHORT).show()
    }

    /** SIUNČIA el. paštu (vardas, pavardė, grupė uždedami automatiškai). */
    fun send(activityContext: android.content.Context) {
        val bitmap = finalBitmap() ?: return
        sendByEmail(activityContext, bitmap)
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

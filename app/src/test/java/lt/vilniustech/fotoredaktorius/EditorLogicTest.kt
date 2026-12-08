package lt.vilniustech.fotoredaktorius

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import lt.vilniustech.fotoredaktorius.editor.EditHistory
import lt.vilniustech.fotoredaktorius.editor.EditorState
import lt.vilniustech.fotoredaktorius.editor.FrameItem
import lt.vilniustech.fotoredaktorius.editor.ItemKind
import lt.vilniustech.fotoredaktorius.editor.PhotoFilter
import lt.vilniustech.fotoredaktorius.editor.Selection
import lt.vilniustech.fotoredaktorius.editor.StickerItem
import lt.vilniustech.fotoredaktorius.editor.StickerType
import lt.vilniustech.fotoredaktorius.editor.TextItem
import lt.vilniustech.fotoredaktorius.editor.hitTest
import lt.vilniustech.fotoredaktorius.editor.sharpenPixels
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Redaktoriaus logikos testai: undo/redo, ryškinimas, elemento suradimas po pirštu. */
class EditorLogicTest {

    private val sepia = EditorState(filter = PhotoFilter.SEPIA)
    private val gray = EditorState(filter = PhotoFilter.GRAYSCALE)

    @Test
    fun newHistoryCannotUndoOrRedo() {
        val h = EditHistory()
        assertFalse(h.canUndo)
        assertFalse(h.canRedo)
    }

    @Test
    fun undoReturnsPreviousState() {
        val h = EditHistory().commit(sepia).undo()
        assertEquals(EditorState(), h.present)
        assertTrue(h.canRedo)
    }

    @Test
    fun redoReturnsUndoneState() {
        val h = EditHistory().commit(sepia).undo().redo()
        assertEquals(sepia, h.present)
        assertFalse(h.canRedo)
    }

    @Test
    fun newChangeAfterUndoClearsRedo() {
        val h = EditHistory().commit(sepia).undo().commit(gray)
        assertEquals(gray, h.present)
        assertFalse(h.canRedo)
    }

    @Test
    fun wholeDragIsOneUndoStep() {
        val start = EditHistory()
        // tempimo metu – daug replace, pabaigoje – vienas commitFrom
        val h = start.replace(sepia).replace(gray).commitFrom(start.present)
        assertEquals(gray, h.present)
        assertEquals(EditorState(), h.undo().present)
        assertFalse(h.undo().canUndo)
    }

    @Test
    fun commitWithoutChangeAddsNoStep() {
        assertFalse(EditHistory().commit(EditorState()).canUndo)
    }

    @Test
    fun sharpenKeepsFlatImageUnchanged() {
        // vienodos spalvos nuotrauka – ryškinti nėra ko
        val pixels = IntArray(9) { 0xFF808080.toInt() }
        assertArrayEquals(pixels, sharpenPixels(pixels, 3, 3))
    }

    @Test
    fun sharpenMakesBrightCenterBrighter() {
        val pixels = IntArray(9) { 0xFF404040.toInt() }
        pixels[4] = 0xFF808080.toInt()
        val result = sharpenPixels(pixels, 3, 3)
        // centras: 5×128 − 4×64 = 384 → apribojama iki 255
        assertEquals(0xFFFFFFFF.toInt(), result[4])
        // kraštai nekeičiami
        assertEquals(pixels[0], result[0])
    }

    @Test
    fun hitTestFindsTopmostItem() {
        val state = EditorState(
            stickers = listOf(StickerItem(StickerType.GLASSES, Offset(100f, 100f), 200f, Color.White)),
            texts = listOf(TextItem("Labas", Offset(100f, 100f), 40f, Color.White)),
            frame = FrameItem(Offset(100f, 100f), 400f, Color.White, 10f),
        )
        // tekstas yra viršuje
        assertEquals(Selection(ItemKind.TEXT, 0), hitTest(state, Offset(100f, 100f)) { 0.5f })
        // ten, kur teksto nėra, bet objektas yra
        assertEquals(Selection(ItemKind.STICKER, 0), hitTest(state, Offset(180f, 100f)) { 0.5f })
        // tik rėmelis
        assertEquals(Selection(ItemKind.FRAME), hitTest(state, Offset(100f, 300f)) { 0.5f })
        // niekur
        assertNull(hitTest(state, Offset(900f, 900f)) { 0.5f })
    }
}

package lt.vilniustech.fotoredaktorius

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import lt.vilniustech.fotoredaktorius.ai.errorMessage
import lt.vilniustech.fotoredaktorius.ai.extractImageBase64
import lt.vilniustech.fotoredaktorius.editor.EditorState
import lt.vilniustech.fotoredaktorius.editor.FrameItem
import lt.vilniustech.fotoredaktorius.editor.ItemKind
import lt.vilniustech.fotoredaktorius.editor.Selection
import lt.vilniustech.fotoredaktorius.editor.StickerItem
import lt.vilniustech.fotoredaktorius.editor.StickerType
import lt.vilniustech.fotoredaktorius.editor.TextItem
import lt.vilniustech.fotoredaktorius.editor.hitTest
import lt.vilniustech.fotoredaktorius.editor.sharpenPixels
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Logikos testai: ryškinimas, elemento suradimas po pirštu, AI atsakymo JSON. */
class EditorLogicTest {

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
        assertEquals(Selection(ItemKind.TEXT, 0), hitTest(state, Offset(100f, 100f)) { 0.5f })
        assertEquals(Selection(ItemKind.STICKER, 0), hitTest(state, Offset(180f, 100f)) { 0.5f })
        assertEquals(Selection(ItemKind.FRAME), hitTest(state, Offset(100f, 300f)) { 0.5f })
        assertNull(hitTest(state, Offset(900f, 900f)) { 0.5f })
    }

    @Test
    fun imageIsReadFromCloudflareResponse() {
        val response = """{"result":{"image":"iVBORw0K"},"success":true,"errors":[],"messages":[]}"""
        assertEquals("iVBORw0K", extractImageBase64(response))
    }

    @Test
    fun noImageInResponse() {
        assertNull(extractImageBase64("""{"result":{},"success":true}"""))
        assertNull(extractImageBase64("ne JSON"))
    }

    @Test
    fun errorMessageIsRead() {
        val response = """{"success":false,"errors":[{"code":10000,"message":"Authentication error"}]}"""
        assertEquals("Authentication error", errorMessage(response))
        assertNull(errorMessage("ne JSON"))
    }
}

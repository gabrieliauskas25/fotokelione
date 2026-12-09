package lt.vilniustech.fotoredaktorius

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import lt.vilniustech.fotoredaktorius.ai.buildRequestJson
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
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Logikos testai: ryškinimas, elemento suradimas po pirštu, Gemini JSON. */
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
    fun requestContainsInstructionAndPhoto() {
        val json = JSONObject(buildRequestJson("Uždėk akinius", "QUJD"))
        val parts = json.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals("Uždėk akinius", parts.getJSONObject(0).getString("text"))
        val image = parts.getJSONObject(1).getJSONObject("inline_data")
        assertEquals("image/jpeg", image.getString("mime_type"))
        assertEquals("QUJD", image.getString("data"))
    }

    @Test
    fun imageIsFoundAfterTextPart() {
        val response = """
            {"candidates":[{"content":{"parts":[
                {"text":"Štai paredaguota nuotrauka"},
                {"inlineData":{"mimeType":"image/png","data":"iVBORw0K"}}
            ]}}]}
        """
        assertEquals("iVBORw0K", extractImageBase64(response))
    }

    @Test
    fun noImageWhenAiAnswersOnlyText() {
        val response = """{"candidates":[{"content":{"parts":[{"text":"Negaliu"}]}}]}"""
        assertNull(extractImageBase64(response))
    }

    @Test
    fun errorMessageIsRead() {
        assertEquals("API key not valid", errorMessage("""{"error":{"code":400,"message":"API key not valid"}}"""))
        assertNull(errorMessage("ne JSON"))
    }
}

package eu.kanade.tachiyomi.ui.reader.tts

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NaturalTextTest {

    @Test
    fun `the language comes from the letters`() {
        assertEquals("en", NaturalText.language("The old king never slept, and everyone in the palace knew why he was afraid."))
        assertEquals("ja", NaturalText.language("彼は言った。「行こう」"))
        assertEquals("ko", NaturalText.language("안녕하세요. 갑시다."))
        assertEquals(NaturalText.ANY, NaturalText.language("Él dijo que no quería ir a la ciudad porque la noche era muy fría."))
        assertEquals(NaturalText.ANY, NaturalText.language("12 * 3"))
    }

    @Test
    fun `chinese and thai go to the phone's own voice`() {
        assertNull(NaturalText.language("他说：你好。我们走吧。"))
        assertNull(NaturalText.language("สวัสดีครับ"))
    }

    @Test
    fun `pieces keep every word, start short and never get too long`() {
        val text = "He looked up. " + "Then he walked on, past the gate and the well, and said nothing at all to anyone there. ".repeat(12)
        val pieces = NaturalText.pieces(text, "en")
        assertTrue(pieces.first().length <= 140)
        assertTrue(pieces.all { it.length <= 280 })
        assertEquals(text.trim().split(" "), pieces.joinToString(" ").split(" "))
    }

    @Test
    fun `a title or an initial doesn't end a sentence`() {
        val text = "x".repeat(130) + ". Mr. Vale met J. K. Rowe."
        assertEquals("Mr. Vale met J. K. Rowe.", NaturalText.pieces(text, "en").last())
    }

    @Test
    fun `one endless word still gets through`() {
        val pieces = NaturalText.pieces("a".repeat(1000), "en")
        assertEquals(1000, pieces.sumOf { it.length })
        assertTrue(pieces.all { it.length <= 280 })
    }

    @Test
    fun `a line of stars is a pause`() {
        assertFalse(NaturalText.hasWords("* * *"))
        assertTrue(NaturalText.pieces("* * *", "en").isEmpty())
    }

    @Test
    fun `quotes, dashes and brackets become what the voices know`() {
        assertEquals("<en>\"They're here\" - System +20!</en>", NaturalText.prepare("“They’re here” — [System] +20!", "en"))
        assertEquals("<en>No end.</en>", NaturalText.prepare("No end", "en"))
    }

    @Test
    fun `characters without a number are left out`() {
        val index = IntArray(128) { if (it == 'b'.code) -1 else it }
        assertArrayEquals(longArrayOf('a'.code.toLong(), 'c'.code.toLong()), NaturalText.ids("abcé", index))
    }
}

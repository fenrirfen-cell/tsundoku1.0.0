package eu.kanade.tachiyomi.ui.reader.tts

import java.text.Normalizer

/**
 * Gets a novel's text ready for the natural voices (Supertonic 3): which language to say it in, pieces short enough
 * to say in one go, and the characters the model knows. Pure Kotlin, so it's covered by unit tests.
 */
object NaturalText {

    /** The model says "the language of the text itself" for this one. */
    const val ANY = "na"

    private val englishWords = setOf(
        "the", "and", "of", "to", "a", "in", "was", "he", "she", "his", "her", "it", "that", "with", "as", "had",
        "for", "you", "i", "is", "on", "at", "be", "not", "this", "they", "but", "him", "from", "were",
    )

    /** Dots that don't end a sentence. */
    private val shortForms = setOf("mr", "mrs", "ms", "dr", "st", "vs", "lv", "no", "prof", "jr", "sr", "e.g", "i.e")

    /**
     * The language tag for [text], or null when these voices can't read it (Chinese, Thai, Hebrew and so on): the
     * phone's own voice reads those.
     */
    fun language(text: String): String? {
        var latin = 0
        var hangul = 0
        var kana = 0
        var han = 0
        var cyrillic = 0
        var greek = 0
        var arabic = 0
        var hindi = 0
        var other = 0
        for (c in text.take(SAMPLE)) {
            if (!c.isLetter()) continue
            when (Character.UnicodeScript.of(c.code)) {
                Character.UnicodeScript.LATIN -> latin++
                Character.UnicodeScript.HANGUL -> hangul++
                Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA -> kana++
                Character.UnicodeScript.HAN -> han++
                Character.UnicodeScript.CYRILLIC -> cyrillic++
                Character.UnicodeScript.GREEK -> greek++
                Character.UnicodeScript.ARABIC -> arabic++
                Character.UnicodeScript.DEVANAGARI -> hindi++
                Character.UnicodeScript.COMMON, Character.UnicodeScript.INHERITED -> Unit
                else -> other++
            }
        }
        // Japanese is kana with kanji in between; kanji alone is Chinese, which these voices don't speak
        val japanese = if (kana * 8 >= han) kana + han else 0
        if (japanese == 0) other += han
        val counts = listOf(
            latin to "latin", hangul to "ko", japanese to "ja", cyrillic to "cyrillic", greek to "el", arabic to "ar", hindi to "hi", other to null,
        )
        val (most, script) = counts.maxBy { it.first }
        if (most == 0) return ANY
        return when (script) {
            "latin" -> if (looksEnglish(text)) "en" else ANY
            "cyrillic" -> ANY
            else -> script
        }
    }

    private fun looksEnglish(text: String): Boolean {
        val words = text.take(SAMPLE).lowercase().split(Regex("[^\\p{L}']+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return false
        // a line or two is too little to judge by, and plain letters are English far more often than not
        if (words.size < 12) return text.all { it.code < 0x80 || !it.isLetter() }
        return words.count { it in englishWords } * 100 >= words.size * 12
    }

    /** False for "* * *", "……" and the like: they're a pause, not words. */
    fun hasWords(text: String): Boolean = text.any { it.isLetterOrDigit() }

    /**
     * [text] in pieces of whole sentences. The first piece is short, so the voice starts quickly; long sentences break
     * at a comma or a space.
     */
    fun pieces(text: String, language: String): List<String> {
        val tight = language == "ko" || language == "ja"
        val limit = if (tight) 110 else 280
        val first = if (tight) 60 else 140
        val out = ArrayList<String>()
        val now = StringBuilder()
        fun flush() {
            val s = now.toString().trim()
            if (s.isNotEmpty()) out.add(s)
            now.clear()
        }
        for (sentence in sentences(text)) {
            val room = if (out.isEmpty()) first else limit
            if (now.isNotEmpty() && now.length + sentence.length > room) flush()
            var rest = sentence
            while (rest.length > limit) {
                val cut = breakPoint(rest, limit)
                now.append(rest, 0, cut)
                flush()
                rest = rest.substring(cut)
            }
            now.append(rest)
        }
        flush()
        // a piece with no words in it ("!!") goes with the one before
        return out.filter(::hasWords)
    }

    private fun breakPoint(s: String, limit: Int): Int {
        val head = s.substring(0, limit)
        val pause = head.lastIndexOfAny(charArrayOf(',', ';', ':', '—', '、', '，'))
        if (pause > limit / 3) return pause + 1
        val space = head.lastIndexOf(' ')
        if (space > limit / 3) return space + 1
        // never through the middle of a surrogate pair
        return if (s[limit - 1].isHighSurrogate()) limit - 1 else limit
    }

    private fun sentences(text: String): List<String> {
        val out = ArrayList<String>()
        var start = 0
        var i = 0
        while (i < text.length) {
            val c = text[i]
            i++
            val wide = c == '。' || c == '！' || c == '？'
            if (!wide && c != '.' && c != '!' && c != '?' && c != '…') continue
            while (i < text.length && text[i] in ENDINGS) i++
            if (i >= text.length) break
            if (!wide && !text[i].isWhitespace()) continue
            if (c == '.') {
                val word = text.substring(start, i - 1).takeLastWhile { !it.isWhitespace() }.lowercase().trimStart('"', '“', '(', '\'')
                if (word in shortForms || word.length == 1) continue
            }
            while (i < text.length && text[i].isWhitespace()) i++
            out.add(text.substring(start, i))
            start = i
        }
        if (start < text.length) out.add(text.substring(start))
        return out
    }

    /** [text] the way the model was taught to read it, between its language tags. */
    fun prepare(text: String, language: String): String {
        val raw = text.replace('´', '\'').replace('\u2011', '-')
        val s = StringBuilder()
        for (c in Normalizer.normalize(raw, Normalizer.Form.NFKD)) {
            when (c) {
                '–', '—', '\u2010' -> s.append('-')
                '“', '”', '„', '«', '»' -> s.append('"')
                '‘', '’', '`' -> s.append('\'')
                '_', '[', ']', '|', '/', '#', '→', '←', '*', '~', '•', '<', '>' -> s.append(' ')
                '♥', '☆', '♡', '©', '\\' -> Unit
                '@' -> s.append(" at ")
                // symbols and dingbats
                in '\u2600'..'\u27BF' -> Unit
                else -> if (!c.isSurrogate()) s.append(c)
            }
        }
        var t = s.toString()
            .replace("e.g.,", "for example, ").replace("i.e.,", "that is, ")
            .replace(Regex("\\.{4,}"), "...")
            .replace(Regex(" (?=[,.!?;:'])"), "")
            .replace(Regex("\"{2,}"), "\"").replace(Regex("'{2,}"), "'")
            .replace(Regex("\\s+"), " ").trim()
        if (t.isNotEmpty() && t.last() !in ".!?;:,'\")}…。」』】〉》›") t += "."
        return "<$language>$t</$language>"
    }

    /** What the model reads: one number per character. Characters it never learned are left out. */
    fun ids(prepared: String, index: IntArray): LongArray {
        val out = LongArray(prepared.length)
        var n = 0
        for (c in prepared) {
            val id = index.getOrElse(c.code) { -1 }
            if (id >= 0) out[n++] = id.toLong()
        }
        return out.copyOf(n)
    }

    private const val SAMPLE = 4000
    private const val ENDINGS = ".!?…。！？\"'”’)]」』】"
}

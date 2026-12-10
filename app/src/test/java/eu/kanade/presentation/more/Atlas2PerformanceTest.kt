package eu.kanade.presentation.more

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Phase F timing checks (JVM, generous bounds so a slow CI runner doesn't flake): the work done per reader report and
 * per Expedition sentence stays far below a frame. The UI thread itself only offers a report to a bounded queue.
 */
class Atlas2PerformanceTest {

    private fun timeMs(block: () -> Unit): Double {
        val t0 = System.nanoTime(); block(); return (System.nanoTime() - t0) / 1e6
    }

    @Test
    fun dwellReportIsCheapOnALongChapter() {
        val ps = List(1500) { i -> "Paragraph $i " + "word ".repeat(40) }
        val d = MugiCompanionText.Dwell(ps)
        repeat(50) { d.report(it / 1500f, (it + 8) / 1500f, it * 300L) } // warm-up
        val n = 2000
        val ms = timeMs { repeat(n) { i -> d.report((i % 1400) / 1500f, (i % 1400 + 8) / 1500f, 20_000L + i * 300L) } }
        println("Dwell.report: %.4f ms per report (1500 paragraphs)".format(ms / n))
        assertTrue(ms / n < 2.0, "per report ${ms / n} ms")
    }

    @Test
    fun sentenceParsingIsCheap() {
        repeat(20) { MugiExpedition.parse("completed revenge manhwa like Solo Leveling") }
        val n = 200
        val ms = timeMs { repeat(n) { MugiExpedition.parse("short isekai light novels from the 2010s with romance, hidden gems like Overlord and Re Zero") } }
        println("MugiExpedition.parse: %.3f ms per sentence".format(ms / n))
        assertTrue(ms / n < 20.0, "per sentence ${ms / n} ms")
    }
}

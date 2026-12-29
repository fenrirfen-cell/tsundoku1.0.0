package eu.kanade.tachiyomi.source

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test
import java.io.File
import java.io.IOException

class MugiAskBookTest {
    @Test fun `the page goes first and the card lets go`() = runBlocking {
        var card: Throwable? = null
        val quiet = async { runCatching { MugiAskBook.one(1, "/a", front = false) { awaitCancellation() } }.onFailure { card = it } }
        delay(50)
        withTimeout(2_000) { MugiAskBook.one(1, "/a", front = true) { "page" } } shouldBe "page"
        quiet.await()
        (card is IOException) shouldBe true
    }

    @Test fun `never two questions about one book at once`() = runBlocking {
        var now = 0
        var most = 0
        List(6) { i -> async { MugiAskBook.one(1, "/a", front = i % 2 == 0) { now++; most = maxOf(most, now); delay(10); now-- } } }.forEach { runCatching { it.await() } }
        most shouldBe 1
    }

    /** Extensions for 1.6 throw on the old questions: nothing in the app may ask them. */
    @Test fun `nobody asks the old way`() {
        // run from the app's own folder, or from the one that puts it into MugiVerse
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.flatMap { sequenceOf(File(it, "app/src/main/java"), File(it, "src/main/java")) }
            .first { File(it, "eu/kanade/tachiyomi/source/MugiAskBook.kt").isFile }
        val old = Regex("""\b(\w+)\.(getMangaDetails|getChapterList)\(""")
        root.walk().filter { it.extension == "kt" }.flatMap { f -> old.findAll(f.readText()).map { f.name to it.groupValues[1] } }
            .filter { it.second !in setOf("super", "api") }.toList() shouldBe emptyList()
    }
}

package eu.kanade.tachiyomi.ui.browse

import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.SManga
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.data.source.FirstPages
import java.util.concurrent.atomic.AtomicInteger

class FirstPagesTest {
    private val asked = AtomicInteger()
    private val page = MangasPage(listOf(mockk<SManga>()), true)

    private fun source(answer: suspend () -> MangasPage) = mockk<Source> {
        every { id } returns 7L
        coEvery { getPopularManga(1) } coAnswers { asked.incrementAndGet(); answer() }
    }

    @BeforeEach fun start() { FirstPages.forget(); FirstPages.hostOf = { "site.example" } }

    @AfterEach fun end() { FirstPages.forget(); FirstPages.hostOf = { null } }

    @Test
    fun `Home and the source page share one question`() = runBlocking {
        val s = source { delay(50); page }
        listOf(async { FirstPages.popular(s) }, async { FirstPages.popular(s) }).awaitAll() shouldBe listOf(page, page)
        FirstPages.popular(s) shouldBe page
        asked.get() shouldBe 1
    }

    @Test
    fun `a failure is not kept`() = runBlocking {
        val s = source { if (asked.get() == 1) error("down") else page }
        runCatching { FirstPages.popular(s) }.isFailure shouldBe true
        FirstPages.popular(s) shouldBe page
    }

    @Test
    fun `Check again asks for new ones, and so does an updated extension`() = runBlocking {
        val s = source { page }
        FirstPages.popular(s)
        FirstPages.forget()
        FirstPages.popular(s)
        FirstPages.popular(source { page })
        asked.get() shouldBe 3
    }

    @Test
    fun `books on the phone are always read again`() = runBlocking {
        FirstPages.hostOf = { null }
        val s = source { page }
        FirstPages.popular(s)
        FirstPages.popular(s)
        asked.get() shouldBe 2
    }
}

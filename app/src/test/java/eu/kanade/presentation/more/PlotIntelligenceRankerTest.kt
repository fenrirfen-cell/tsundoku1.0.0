package eu.kanade.presentation.more

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class PlotIntelligenceRankerTest {
    private fun doc(id: String, text: String, format: String = "Manhwa", rank: Int = 1) =
        PlotIntelligenceRanker.Doc(id, listOf(id), text, format, 2020, rank)

    @Test fun plotEvidenceCanBeatProviderRank() {
        val results = PlotIntelligenceRanker.rank("hunter levels up in dungeon", "Manhwa", 0, listOf(
            doc("a", "school romance"),
            doc("b", "hunter enters dungeon and receives leveling system", rank = 8),
        ))
        assertEquals("b", results.first().doc.key)
    }

    @Test fun unrelatedCandidatesAreNotReturned() {
        assertTrue(PlotIntelligenceRanker.rank("space pirates", "", 0, listOf(doc("a", "school romance"))).isEmpty())
    }

    @Test fun multilingualAliasesMapToConcepts() {
        assertTrue(PlotIntelligenceRanker.concepts("환생 修仙").containsAll(setOf("reincarnation", "cultivation")))
    }

    @Test fun explicitFormatDisambiguates() {
        val results = PlotIntelligenceRanker.rank("cultivation", "Novel", 0, listOf(
            doc("comic", "cultivation", "Manhua"),
            doc("novel", "cultivation", "Novel", 4),
        ))
        assertEquals("novel", results.first().doc.key)
    }

    @Test fun retrievalPreservesFullClueAndUsesOriginalScript() {
        val query = "환생한 검사가 학교로 돌아간다"
        val results = PlotIntelligenceRanker.retrievalQueries(query, "Manhwa")
        assertEquals(listOf("en", "ko"), results.map { it.language })
        assertTrue(results.all { it.text == query })
        assertEquals("zh", PlotIntelligenceRanker.retrievalQueries("重生修仙", "").last().language)
        assertEquals("ja", PlotIntelligenceRanker.retrievalQueries("異世界に転生", "").last().language)
    }

    @Test fun retrievalAddsFormatAndDoesNotInventTitles() {
        val query = "a hunter enters a dungeon"
        val results = PlotIntelligenceRanker.retrievalQueries(query, "Manhwa")
        assertEquals(2, results.size)
        assertEquals(query, results.first().text)
        assertEquals("hunter enters dungeon Manhwa", results.last().text)
        assertTrue(PlotIntelligenceRanker.retrievalQueries(" ", "").isEmpty())
    }

    @Test fun longPlotUsesShortFormatConstrainedQueryFirst() {
        val clue = "a manga where a detective investigates mysterious disappearances in a remote village"
        val queries = PlotIntelligenceRanker.retrievalQueries(clue, "Manga")
        assertEquals(3, queries.size)
        assertEquals(clue, queries[1].text)
        assertTrue(queries.first().text.endsWith(" Manga"))
        assertEquals(4, queries.first().text.split(" ").size)
        assertTrue(queries.first().text.contains("disappearances"))
    }

    @Test fun titleRankingUsesProviderOrderAndPrimaryAliases() {
        assertTrue(PlotIntelligenceRanker.titlePrior(1, true, true) > PlotIntelligenceRanker.titlePrior(4, true, true))
        assertTrue(PlotIntelligenceRanker.titlePrior(2, true, true) > PlotIntelligenceRanker.titlePrior(2, false, true))
        assertTrue(PlotIntelligenceRanker.popularityPrior(100000) > PlotIntelligenceRanker.popularityPrior(1000))
        assertEquals(0.0, PlotIntelligenceRanker.popularityPrior(0))
    }

    @Test fun formatIsInferredOnlyFromExplicitLeadingClue() {
        assertEquals("Novel", PlotIntelligenceRanker.leadingFormat("a chinese web novel about a cultivator"))
        assertEquals("Manhua", PlotIntelligenceRanker.leadingFormat("chinese comic about esports"))
        assertEquals("Manga", PlotIntelligenceRanker.leadingFormat("manga where a boy travels"))
        assertEquals("", PlotIntelligenceRanker.leadingFormat("a man reads a novel that becomes reality"))
        assertEquals("", PlotIntelligenceRanker.leadingFormat("webtoon about a detective"))
    }

    @Test fun wikipediaDisambiguatorsDoNotChangeWorkTitle() {
        assertEquals("Example", PlotIntelligenceRanker.wikiTitle("Example (webtoon)"))
        assertEquals("Example", PlotIntelligenceRanker.wikiTitle("Example (Chinese novel)"))
        assertEquals("Example (Part Two)", PlotIntelligenceRanker.wikiTitle("Example (Part Two)"))
    }

    @Test fun earlyReturnRequiresStrongAndDistinctEvidence() {
        assertTrue(PlotIntelligenceRanker.decisive(0.70, 0.40, 4))
        assertFalse(PlotIntelligenceRanker.decisive(0.70, 0.68, 6))
        assertFalse(PlotIntelligenceRanker.decisive(0.70, 0.20, 2))
        assertFalse(PlotIntelligenceRanker.decisive(0.40, 0.10, 5))
    }

    @Test fun deterministicTieBreakAndBoundedPool() {
        val docs = (1..100).map { doc(it.toString(), "cultivation") }
        val results = PlotIntelligenceRanker.rank("cultivation", "", 0, docs)
        assertEquals(80, results.size)
        assertEquals("1", results.first().doc.key)
    }
}

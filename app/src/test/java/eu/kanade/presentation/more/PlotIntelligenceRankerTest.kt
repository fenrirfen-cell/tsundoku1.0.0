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

    @Test fun deterministicTieBreakAndBoundedPool() {
        val docs = (1..100).map { doc(it.toString(), "cultivation") }
        val results = PlotIntelligenceRanker.rank("cultivation", "", 0, docs)
        assertEquals(80, results.size)
        assertEquals("1", results.first().doc.key)
    }
}

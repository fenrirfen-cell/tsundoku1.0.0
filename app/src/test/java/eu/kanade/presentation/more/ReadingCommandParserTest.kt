package eu.kanade.presentation.more

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ReadingCommandParserTest {
    private fun p(s: String) = ReadingCommandParser.parse(s)

    @Test
    fun find() {
        assertEquals(ReadingCommand.Find("cooking", ReadType.MANHWA), p("find a manhwa about cooking"))
        assertEquals(ReadingCommand.Find("", ReadType.NOVEL), p("show me light novels"))
        assertEquals(ReadingCommand.Find("One Piece", null), p("search for One Piece"))
        assertEquals(ReadingCommand.Find("", ReadType.MANHUA), p("manhua"))
        assertEquals(ReadingCommand.Find("", ReadType.WEBTOON), p("show my webtoons"))
    }

    @Test
    fun sourcesOnlyWhenAsked() {
        assertEquals(ReadingCommand.SearchSources("Blue Lock"), p("search sources for Blue Lock"))
        assertEquals(ReadingCommand.SearchSources("Blue Lock"), p("find Blue Lock online"))
    }

    @Test
    fun resume() {
        assertEquals(ReadingCommand.Continue(null), p("continue"))
        assertEquals(ReadingCommand.Continue(null), p("continue reading"))
        assertEquals(ReadingCommand.Continue("Frieren"), p("resume Frieren"))
        assertEquals(ReadingCommand.Continue("Frieren"), p("next chapter of Frieren"))
        assertEquals(ReadingCommand.Continue("Solo Leveling"), p("read Solo Leveling"))
        assertEquals(ReadingCommand.NewChapters, p("what has new chapters?"))
        assertEquals(ReadingCommand.NewChapters, p("any new chapters"))
    }

    @Test
    fun recommend() {
        assertEquals(ReadingCommand.Recommend(null), p("what should I read?"))
        assertEquals(ReadingCommand.Recommend(ReadType.MANHWA), p("recommend a manhwa"))
    }

    @Test
    fun relatedAndAdaptations() {
        assertEquals(ReadingCommand.Related("Vinland Saga", RelatedKind.SEQUELS), p("sequels to Vinland Saga"))
        assertEquals(ReadingCommand.Related("Frieren", RelatedKind.ANIME), p("is there an anime of Frieren"))
        assertEquals(ReadingCommand.Related("Berserk", RelatedKind.RELATED), p("related to Berserk"))
        assertEquals(ReadingCommand.Related("Mushoku Tensei", RelatedKind.SEQUELS), p("what comes after Mushoku Tensei"))
    }

    @Test
    fun tools() {
        assertEquals(ReadingCommand.Tool(ReadingTool.ATLAS, null), p("atlas"))
        assertEquals(ReadingCommand.Tool(ReadingTool.BRIDGE, "Chainsaw Man"), p("bridge Chainsaw Man"))
        assertEquals(ReadingCommand.Tool(ReadingTool.MEMORY, "Frieren"), p("recap Frieren"))
        assertEquals(ReadingCommand.Tool(ReadingTool.MEMORY, "Frieren"), p("what happened in Frieren"))
        assertEquals(ReadingCommand.Tool(ReadingTool.PLAN, "One Piece"), p("plan One Piece"))
        assertEquals(ReadingCommand.Tool(ReadingTool.PLAN, "One Piece"), p("how long to catch up on One Piece"))
        assertEquals(ReadingCommand.Tool(ReadingTool.BRIDGE, "Jujutsu Kaisen"), p("where does the anime of Jujutsu Kaisen end"))
    }

    @Test
    fun watchingGoesToCinema() {
        assertEquals(ReadingCommand.Watch("Frieren"), p("watch Frieren"))
        assertEquals(ReadingCommand.Watch("Chainsaw Man"), p("watch the anime of Chainsaw Man"))
    }

    @Test
    fun unknown() {
        assertNull(p(""))
        assertNull(p("banana"))
        assertEquals(ReadingCommand.Help, p("help"))
    }
}

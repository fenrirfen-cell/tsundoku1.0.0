package eu.kanade.presentation.more

/*
 * Reading Assistant: what was asked, in plain rules (no AI service, works offline). Pure, unit-tested.
 */

/** Kinds of reading the Library can tell apart (Knowledge Base `types.json`, then the book's own tags). */
enum class ReadType(val label: String, val plural: String) {
    MANGA("manga", "manga"),
    MANHWA("manhwa", "manhwa"),
    MANHUA("manhua", "manhua"),
    WEBTOON("webtoon", "webtoons"),
    NOVEL("novel", "novels"),
    ONESHOT("one-shot", "one-shots"),
}

enum class ReadingTool { ATLAS, UNIVERSE, BRIDGE, MEMORY, PLAN }

enum class RelatedKind { SEQUELS, RELATED, ANIME }

sealed interface ReadingCommand {
    /** Look in your Library (and offer a source search): [query] may be blank when only a type was asked for. */
    data class Find(val query: String, val type: ReadType?) : ReadingCommand

    /** Search your installed sources (only when asked). */
    data class SearchSources(val query: String) : ReadingCommand

    /** Continue where you stopped: a named book, or your latest reading when [title] is null. */
    data class Continue(val title: String?) : ReadingCommand

    data object NewChapters : ReadingCommand

    data class Recommend(val type: ReadType?) : ReadingCommand

    data class Related(val title: String, val kind: RelatedKind) : ReadingCommand

    data class Tool(val tool: ReadingTool, val title: String?) : ReadingCommand

    /** A watching request in the Library: answered with "Watch in Cinema" (switch only on tap). */
    data class Watch(val title: String) : ReadingCommand

    data object Help : ReadingCommand
}

object ReadingCommandParser {

    private fun typeOf(word: String): ReadType? = when (word.lowercase().trimEnd('s')) {
        "manga" -> ReadType.MANGA
        "manhwa" -> ReadType.MANHWA
        "manhua" -> ReadType.MANHUA
        "webtoon" -> ReadType.WEBTOON
        "novel", "light novel", "web novel", "ln", "wn" -> ReadType.NOVEL
        "one-shot", "oneshot", "one shot" -> ReadType.ONESHOT
        "comic" -> null
        else -> null
    }

    private const val TYPES = "light novels?|web novels?|novels?|manhwas?|manhuas?|webtoons?|mangas?|one-?shots?|ln|wn"

    private fun findType(text: String): ReadType? =
        Regex("\\b($TYPES)\\b", RegexOption.IGNORE_CASE).find(text)?.value?.let { typeOf(it) }

    /** Removes polite filler and quotes around titles. */
    private fun clean(s: String): String = s.trim()
        .replace(Regex("^(please|pls|hey|can you|could you|i want to|i'd like to|let's|lets)\\s+", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s+(please|pls|for me|now)$", RegexOption.IGNORE_CASE), "")
        .trim().trim('"', '\'', '“', '”', '‘', '’', '?', '!', '.').trim()

    /** "the anime of X" → X, removing a trailing "manga"/"novel" word that only names the kind. */
    private fun titleOnly(s: String): String = clean(s)
        .replace(Regex("\\s+(manga|manhwa|manhua|webtoon|novel|light novel|series|book)$", RegexOption.IGNORE_CASE), "")
        .trim()

    fun parse(input: String): ReadingCommand? {
        val raw = clean(input)
        if (raw.isEmpty()) return null
        val t = raw.lowercase()

        // help
        if (t in setOf("help", "what can you do", "what can i ask", "commands")) return ReadingCommand.Help

        // watching asked in the Library → Cinema
        Regex("^(?:watch|play|stream)\\s+(?:the\\s+)?(?:anime\\s+(?:of|for)\\s+)?(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let {
            return ReadingCommand.Watch(titleOnly(it.groupValues[1]))
        }

        // story tools
        if (t == "atlas" || t == "reading atlas" || t == "open atlas" || t == "open reading atlas") {
            return ReadingCommand.Tool(ReadingTool.ATLAS, null)
        }
        Regex("^(?:remind me (?:of|what happened in)|what happened in|recap of|catch me up on)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let {
            return ReadingCommand.Tool(ReadingTool.MEMORY, titleOnly(it.groupValues[1]))
        }
        Regex("^(?:how long (?:to|until i) (?:catch up|finish)(?: (?:on|with))?|plan (?:to )?(?:catch up|finish)(?: (?:on|with))?)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let {
            return ReadingCommand.Tool(ReadingTool.PLAN, titleOnly(it.groupValues[1]))
        }
        Regex("^(?:where does the anime (?:of\\s+)?(.+?) (?:end|stop)|where (?:do i|to) (?:start|continue) (?:reading )?after (?:the )?anime(?: of)?\\s+(.+))$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val title = m.groupValues[1].ifBlank { m.groupValues[2] }
            return ReadingCommand.Tool(ReadingTool.BRIDGE, titleOnly(title))
        }

        Regex("^(?:open\\s+)?(?:story\\s+)?(bridge|recap|memory|story memory|plan|catch-?up plan|universe)(?:\\s+(?:for|of|me on))?\\s*(.*)$", RegexOption.IGNORE_CASE)
            .find(raw)?.let { m ->
                val tool = when (m.groupValues[1].lowercase()) {
                    "bridge" -> ReadingTool.BRIDGE
                    "recap", "memory", "story memory" -> ReadingTool.MEMORY
                    "universe" -> ReadingTool.UNIVERSE
                    else -> ReadingTool.PLAN
                }
                return ReadingCommand.Tool(tool, titleOnly(m.groupValues[2]).ifBlank { null })
            }

        // related works and adaptations
        Regex("^(?:is there (?:an?\\s+)?|are there (?:any\\s+)?|show (?:me\\s+)?(?:the\\s+)?)?(anime|adaptations?|sequels?|prequels?|related|spin-?offs?|side stories)\\s+(?:of|to|for|from)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(raw)?.let { m ->
                val kind = when (m.groupValues[1].lowercase().trimEnd('s')) {
                    "anime", "adaptation" -> RelatedKind.ANIME
                    "sequel", "prequel" -> RelatedKind.SEQUELS
                    else -> RelatedKind.RELATED
                }
                return ReadingCommand.Related(titleOnly(m.groupValues[2]), kind)
            }
        Regex("^(?:what(?:'s| is| comes) (?:after|next after)|what to read after)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let {
            return ReadingCommand.Related(titleOnly(it.groupValues[1]), RelatedKind.SEQUELS)
        }
        Regex("^(?:is|does)\\s+(.+?)\\s+(?:have an anime|an anime|animated)\\??$", RegexOption.IGNORE_CASE).find(raw)?.let {
            return ReadingCommand.Related(titleOnly(it.groupValues[1]), RelatedKind.ANIME)
        }

        // new chapters
        if (Regex("\\b(new chapters?|what(?:'s| is| has) new|any updates|what updated|new releases?)\\b", RegexOption.IGNORE_CASE).containsMatchIn(t)) {
            return ReadingCommand.NewChapters
        }

        // continue / resume
        Regex("^(?:continue|resume|keep)(?:\\s+reading)?\\s*(.*)$", RegexOption.IGNORE_CASE).find(raw)?.let {
            val title = titleOnly(it.groupValues[1]).removePrefix("with ").trim()
            return ReadingCommand.Continue(title.ifBlank { null }?.takeUnless { it.equals("where i left off", true) || it.equals("my book", true) })
        }
        Regex("^(?:next|latest|newest)\\s+chapter\\s+(?:of|in|for)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let {
            return ReadingCommand.Continue(titleOnly(it.groupValues[1]))
        }
        Regex("^(?:read|open)\\s+(?:some\\s+|a\\s+|an\\s+|my\\s+)?(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let {
            val rest = it.groupValues[1]
            val type = findType(rest)
            return if (type != null && rest.trim().split(Regex("\\s+")).size <= 2) ReadingCommand.Find("", type)
            else ReadingCommand.Continue(titleOnly(rest))
        }
        if (t == "where was i" || t == "where did i stop" || t == "pick up where i left off") return ReadingCommand.Continue(null)

        // recommendations
        if (Regex("\\b(recommend|suggest|what should i read|something to read|what to read|anything good|i'm bored|im bored)\\b", RegexOption.IGNORE_CASE).containsMatchIn(t)) {
            return ReadingCommand.Recommend(findType(t))
        }

        // source search, only when sources/online is named
        Regex("^(?:search|find|look for|look up)\\s+(?:sources|online|extensions|everywhere)\\s+(?:for\\s+)?(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let {
            return ReadingCommand.SearchSources(titleOnly(it.groupValues[1]))
        }
        Regex("^(?:search|find|look for|look up)\\s+(.+?)\\s+(?:online|in sources|on sources|in extensions)$", RegexOption.IGNORE_CASE).find(raw)?.let {
            return ReadingCommand.SearchSources(titleOnly(it.groupValues[1]))
        }

        // find / type filters
        Regex("^(?:find|search(?: for)?|look for|show(?: me)?|list|get)\\s+(?:me\\s+)?(?:an?\\s+|some\\s+|my\\s+|all\\s+(?:my\\s+)?)?(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            var rest = m.groupValues[1].trim()
            val type = findType(rest)
            rest = rest.replace(Regex("\\b($TYPES)\\b", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("^(?:about|with|called|named|titled|in my library|i have|i saved)\\s+", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+(?:in my library|i have|i saved)$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+"), " ").trim()
                .replace(Regex("^(?:about|with|called|named|titled)\\s+", RegexOption.IGNORE_CASE), "")
            return ReadingCommand.Find(clean(rest), type)
        }
        // a bare type: "manhwa", "my novels"
        findType(t)?.let { type ->
            val rest = t.replace(Regex("\\b($TYPES)\\b"), " ").replace(Regex("\\b(my|all|the|some)\\b"), " ").trim()
            if (rest.isEmpty()) return ReadingCommand.Find("", type)
        }
        return null
    }
}

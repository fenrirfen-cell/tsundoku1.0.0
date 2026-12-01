package eu.kanade.tachiyomi.data.library

import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Smart Categories: a suggested collection for a book you're saving, only from explicit format
 * tags the source gives (Manhwa, Manhua, Comic, Light Novel, Web Novel…) or the novel flag. A
 * generic "Manga" tag or the language is not taken as proof; when unsure there's no suggestion.
 * It only pre-ticks a matching category in the usual Add to Library dialog: you accept or change
 * it, and nothing is ever moved automatically.
 */
object SmartCategories {
    data class Suggestion(val primary: String, val subtype: String? = null) {
        val label: String get() = if (subtype != null) "$primary › $subtype" else primary
    }

    private const val PREFS = "mugi_smart_categories"
    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    /** On by default for newly saved books; can be turned off. */
    var enabled: Boolean
        get() = prefs()?.getBoolean("enabled", true) ?: true
        set(v) { prefs()?.edit()?.putBoolean("enabled", v)?.apply() }

    fun suggest(manga: Manga): Suggestion? = if (enabled) suggestAlways(manga) else null

    /** The suggestion whatever the switch says (for Organize My Library, which you open yourself). */
    fun suggestAlways(manga: Manga): Suggestion? {
        val tags = manga.genre.orEmpty().map { it.trim().lowercase() }.toSet()
        fun has(vararg t: String) = t.any { it in tags }
        // the source itself, when it only publishes one kind (e.g. web-novel sites)
        val sourceName = runCatching {
            Injekt.get<tachiyomi.domain.source.service.SourceManager>().get(manga.source)?.name.orEmpty().lowercase()
        }.getOrDefault("")
        fun sourceIs(vararg names: String) = names.any { sourceName.contains(it) }
        if (manga.isNovel) {
            return when {
                has("light novel", "light novels", "ln") || sourceIs("j-novel", "jnovel", "yen press") -> Suggestion("Novels", "Light Novels")
                has("web novel", "web novels", "webnovel") ||
                    sourceIs("royal road", "royalroad", "scribble", "wuxiaworld", "webnovel", "novelbin", "novelfull", "freewebnovel", "readnovelfull", "boxnovel", "wtr-lab", "fanmtl", "novelhi", "lightnovelpub", "novelfire", "lnreader") -> Suggestion("Novels", "Web Novels")
                has("traditional novel", "literature", "classic literature", "classics") -> Suggestion("Novels", "Traditional Novels")
                else -> Suggestion("Novels") // the subtype isn't guessed
            }
        }
        return when {
            has("manhwa", "korean webtoon", "korean", "webtoon", "webtoons") -> Suggestion("Manhwa")
            has("manhua", "chinese webtoon", "chinese") -> Suggestion("Manhua")
            has("comic", "comics", "western comic", "western", "graphic novel", "american comic", "superhero") ||
                sourceIs("comick", "readcomic", "comicextra", "getcomics", "batcave", "xoxocomic", "comix") && !has("manga", "manhwa", "manhua") -> Suggestion("Comics")
            // Japanese manga: explicit tag or a Japanese magazine demographic (shounen, seinen…)
            has("japanese", "japanese manga", "shounen", "shonen", "seinen", "shoujo", "shojo", "josei", "kodomo") -> Suggestion("Manga")
            else -> null // ambiguous: Uncategorized
        }
    }

    private val aliases = mapOf(
        "Manga" to listOf("manga"),
        "Manhwa" to listOf("manhwa", "webtoon", "webtoons", "korean"),
        "Manhua" to listOf("manhua", "chinese"),
        "Comics" to listOf("comics", "comic", "western comics"),
        "Novels" to listOf("novels", "novel"),
        "Light Novels" to listOf("light novels", "light novel", "ln"),
        "Web Novels" to listOf("web novels", "web novel", "webnovel", "webnovels"),
        "Traditional Novels" to listOf("traditional novels", "traditional novel", "literature"),
    )

    /** Your existing category for a suggestion (Webtoon counts as Manhwa, Light Novel as Light Novels…). */
    fun findCategory(categories: List<tachiyomi.domain.category.model.Category>, s: Suggestion): tachiyomi.domain.category.model.Category? {
        fun match(name: String) = aliases[name].orEmpty().let { a -> categories.firstOrNull { !it.isSystemCategory && it.name.trim().lowercase() in a } }
        return s.subtype?.let { match(it) } ?: match(s.primary)
    }

    /** The category name to make when none of yours matches. */
    fun categoryName(s: Suggestion): String = s.subtype ?: s.primary
}

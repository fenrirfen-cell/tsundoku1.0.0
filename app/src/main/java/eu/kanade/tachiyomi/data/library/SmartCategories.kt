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
        if (manga.isNovel) {
            return when {
                has("light novel", "light novels", "ln") -> Suggestion("Novels", "Light Novels")
                has("web novel", "web novels", "webnovel") -> Suggestion("Novels", "Web Novels")
                has("traditional novel", "literature", "classic literature") -> Suggestion("Novels", "Traditional Novels")
                else -> Suggestion("Novels") // the subtype isn't guessed
            }
        }
        return when {
            has("manhwa", "korean webtoon") -> Suggestion("Manhwa")
            has("manhua", "chinese webtoon") -> Suggestion("Manhua")
            has("comic", "comics", "western comic", "western", "graphic novel", "american comic") -> Suggestion("Comics")
            else -> null // ambiguous: leave it Uncategorized
        }
    }
}

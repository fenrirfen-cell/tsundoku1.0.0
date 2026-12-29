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
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName(PREFS), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    /** On by default for newly saved books; can be turned off. */
    var enabled: Boolean
        get() = prefs()?.getBoolean("enabled", true) ?: true
        set(v) { prefs()?.edit()?.putBoolean("enabled", v)?.apply() }

    fun suggest(manga: Manga): Suggestion? = if (enabled) suggestAlways(manga) else null

    /** The suggestion whatever the switch says (for Organize My Library, which you open yourself). */
    fun suggestAlways(manga: Manga): Suggestion? {
        // the shared metadata engine's answer comes first (your fixes, trackers, public APIs), no network here
        MugiMetadata.cached(manga.id)?.let { info ->
            val k = info.kind
            if (k != null && (info.manual || info.confidence >= 0.5 || k == MugiMetadata.Kind.NOVEL)) return k.toSuggestion()
        }
        return suggestFromTags(manga)?.first ?: if (manga.isNovel) Suggestion("Novels") else null
    }

    /**
     * What the source's own details say, with how strong that is: an explicit format tag is 1.0, a
     * one-kind source name 0.8, a Japanese magazine demographic 0.5. Null when the source says nothing.
     */
    fun suggestFromTags(manga: Manga): Pair<Suggestion, Double>? {
        val tags = manga.genre.orEmpty().map { it.trim().lowercase() }.toSet()
        fun has(vararg t: String) = t.any { it in tags }
        // the source itself, when it only publishes one kind (e.g. web-novel sites)
        // spaces and dashes don't matter: "Novel Fire" = "novelfire"
        val sourceName = runCatching {
            Injekt.get<tachiyomi.domain.source.service.SourceManager>().get(manga.source)?.name.orEmpty().lowercase()
        }.getOrDefault("").filter { it.isLetterOrDigit() }
        fun sourceIs(vararg names: String) = names.any { sourceName.contains(it) }
        if (manga.isNovel) {
            return when {
                has("light novel", "light novels", "ln") -> Suggestion("Novels", "Light Novels") to 1.0
                sourceIs("jnovel", "yenpress", "ranobedb") -> Suggestion("Novels", "Light Novels") to 0.95
                has("web novel", "web novels", "webnovel") -> Suggestion("Novels", "Web Novels") to 1.0
                // sites that publish web novels (Chinese, Korean and English web serials)
                sourceIs(
                    "royalroad", "scribblehub", "wuxiaworld", "wuxiabox", "wuxiaspot", "webnovel", "novelbin", "novelfull", "freewebnovel",
                    "readnovelfull", "boxnovel", "wtrlab", "fanmtl", "novelhi", "lightnovelpub", "lightnovelworld", "novelfire", "novelarchive",
                    "novelphoenix", "novelbuddy", "mtlnovel", "readwn", "wattpad", "allnovel", "novellive", "empirenovel", "mvlempyr",
                    "novelsonline", "lnmtl", "mtlreader", "novelbuddy", "novelcool", "novelnext", "novelsknight", "readlightnovel", "ranobes",
                ) -> Suggestion("Novels", "Web Novels") to 0.95
                has("traditional novel", "literature", "classic literature", "classics") -> Suggestion("Novels", "Traditional Novels") to 1.0
                else -> null // the subtype isn't guessed
            }
        }
        return when {
            // manhwa and manhua are scrolling comics: they live in Webtoon (the country is kept as the subtype)
            has("manhwa", "korean webtoon", "korean") -> Suggestion("Webtoon", "Manhwa") to 1.0
            has("manhua", "chinese webtoon", "chinese") -> Suggestion("Webtoon", "Manhua") to 1.0
            has("comic", "comics", "western comic", "western", "graphic novel", "american comic", "superhero") -> Suggestion("Comics") to 1.0
            sourceIs("readcomic", "comicextra", "getcomics", "batcave", "xoxocomic", "readallcomics") && !has("manga", "manhwa", "manhua") -> Suggestion("Comics") to 0.8
            has("japanese", "japanese manga") -> Suggestion("Manga") to 1.0
            // "Webtoon" alone is a format, not a country (Japanese and Chinese webtoons exist): a hint only
            has("webtoon", "webtoons") -> Suggestion("Webtoon", "Manhwa") to 0.5
            has("shounen", "shonen", "seinen", "shoujo", "shojo", "josei", "kodomo") -> Suggestion("Manga") to 0.5
            else -> null // ambiguous: Uncategorized
        }
    }

    // ---- "This folder is for…": your own folder names given a type (Korean → Manhwa) ------------

    /** The type label each of your folders was given ("NONE" = not a type), by category id. */
    private val folderTypes: MutableMap<Long, String> by lazy {
        java.util.concurrent.ConcurrentHashMap<Long, String>().also { m ->
            folderPrefs()?.getString("folder_types", null).orEmpty().split(';').forEach { e ->
                val id = e.substringBefore('=').toLongOrNull(); val t = e.substringAfter('=', "")
                if (id != null && t.isNotEmpty()) m[id] = t
            }
        }
    }
    private fun folderPrefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_metadata"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    /** The labels you can give a folder (null = automatic from its name). */
    val folderTypeLabels = listOf("Manga", "Webtoon", "Comics", "Light Novels", "Web Novels", "Novels")

    /** What you set for a folder: a type label, "NONE" (not a type), or null (automatic from its name). */
    fun folderTypeSetting(c: tachiyomi.domain.category.model.Category): String? = folderTypes[c.id]

    /** Gives your folder a type ("Manhwa"), "NONE" for not a type, or null to go back to automatic. */
    fun setFolderType(c: tachiyomi.domain.category.model.Category, label: String?) {
        if (label == null) folderTypes.remove(c.id) else folderTypes[c.id] = label
        folderPrefs()?.edit()?.putString("folder_types", folderTypes.entries.joinToString(";") { "${it.key}=${it.value}" })?.apply()
        // also by folder name in the app's backup (ids change after a restore)
        runCatching {
            val p = eu.kanade.tachiyomi.mugi.MugiProfileData.defaultPrefs(Injekt.get<android.app.Application>())
            val m = p.getString("mugi_folder_types", null).orEmpty().split('\n').filter { it.isNotBlank() && !it.startsWith(c.name + "\t") }.toMutableList()
            if (label != null) m += c.name + "\t" + label
            p.edit().putString("mugi_folder_types", m.joinToString("\n")).apply()
        }
    }

    /** After a restore: folder types come back by folder name. */
    fun restoreFolderTypes(categories: List<tachiyomi.domain.category.model.Category>) {
        val raw = runCatching {
            eu.kanade.tachiyomi.mugi.MugiProfileData.defaultPrefs(Injekt.get<android.app.Application>()).getString("mugi_folder_types", null)
        }.getOrNull().orEmpty()
        if (raw.isBlank()) return
        val byName = raw.split('\n').mapNotNull { l -> l.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        var changed = false
        categories.forEach { c -> if (folderTypes[c.id] == null) byName[c.name]?.let { folderTypes[c.id] = it; changed = true } }
        if (changed) folderPrefs()?.edit()?.putString("folder_types", folderTypes.entries.joinToString(";") { "${it.key}=${it.value}" })?.apply()
    }

    /** The type a folder of yours stands for: what you set, else what its name says; null for your themes. */
    fun typeOfCategory(c: tachiyomi.domain.category.model.Category): String? {
        if (c.isSystemCategory) return null
        folderTypes[c.id]?.let { return if (it == "NONE") null else it }
        return typeOfCategory(c.name)
    }

    fun isTypeCategory(c: tachiyomi.domain.category.model.Category): Boolean = typeOfCategory(c) != null

    /** Which type a category of yours names ("Manhwa", "Light Novels"…), or null for your own themes. */
    fun typeOfCategory(name: String): String? = name.trim().lowercase().let { n -> aliases.entries.firstOrNull { n in it.value }?.key }

    /** True for a category that names a format (Manga, Webtoon, Light Novels…), not one of your own themes. */
    fun isTypeCategory(name: String): Boolean = name.trim().lowercase().let { n -> aliases.values.any { n in it } }

    private val aliases = mapOf(
        "Manga" to listOf("manga"),
        "Manhwa" to listOf("manhwa", "korean"),
        // vertical full-colour comics (Korean manhwa and Japanese/other webtoons): your WEBTOON folder
        "Webtoon" to listOf("webtoon", "webtoons"),
        "Manhua" to listOf("manhua", "chinese"),
        "Comics" to listOf("comics", "comic", "western comics"),
        "Novels" to listOf("novels", "novel"),
        "Light Novels" to listOf("light novels", "light novel", "ln"),
        "Web Novels" to listOf("web novels", "web novel", "webnovel", "webnovels"),
        "Traditional Novels" to listOf("traditional novels", "traditional novel", "literature"),
    )

    /** Your existing category for a suggestion (Webtoon counts as Manhwa, Light Novel as Light Novels…). */
    fun findCategory(categories: List<tachiyomi.domain.category.model.Category>, s: Suggestion): tachiyomi.domain.category.model.Category? {
        // a folder you gave this type wins; then one named after it (unless you said it's not a type)
        fun match(name: String) = categories.firstOrNull { !it.isSystemCategory && folderTypes[it.id] == name }
            ?: aliases[name].orEmpty().let { a -> categories.firstOrNull { !it.isSystemCategory && folderTypes[it.id] == null && it.name.trim().lowercase() in a } }
        // a Webtoon folder takes manhwa when you have no Manhwa folder, and the other way round
        fun matchOrPartner(name: String) = match(name) ?: when (name) {
            "Manhwa" -> match("Webtoon")
            "Webtoon" -> match("Manhwa") ?: match("Manhua")
            else -> null
        }
        return s.subtype?.let { match(it) } ?: matchOrPartner(s.primary)
            // no shelf of their own (owner, Dec 28): web novels go to Light Novels
            ?: if (s.subtype == "Web Novels") match("Light Novels") else null
    }

    /** The category name to make when none of yours matches. */
    fun categoryName(s: Suggestion): String = if (s.primary == "Webtoon") "Webtoon" else s.subtype ?: s.primary
}

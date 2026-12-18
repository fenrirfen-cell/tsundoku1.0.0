package eu.kanade.tachiyomi.mugi

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * MugiVerse Friends "Send my extensions" (owner decision, Dec 18), Library side: the repository addresses only —
 * manga, novel and plugin repositories. Adding a friend's list adds the missing repositories; you then pick the
 * extensions (each APK extension asks Android before installing).
 */
object MugiFriendsLibrary {
    data class Repos(val manga: List<String>, val novel: List<String>, val plugins: List<String>)

    suspend fun repos(): Repos = withContext(Dispatchers.IO) {
        val stores = Injekt.get<mihon.domain.extension.interactor.GetExtensionStores>().get()
        Repos(
            manga = stores.filter { !it.isNovel }.map { it.indexUrl }.distinct(),
            novel = stores.filter { it.isNovel }.map { it.indexUrl }.distinct(),
            plugins = Injekt.get<eu.kanade.tachiyomi.jsplugin.JsPluginManager>().repositories.value.map { it.url }.distinct(),
        )
    }

    /** Adds the repositories this phone doesn't have yet; returns how many were added. */
    suspend fun addMissing(wanted: Repos): Int {
        var added = 0
        val have = withContext(Dispatchers.IO) { Injekt.get<mihon.domain.extension.interactor.GetExtensionStores>().get().map { it.indexUrl }.toSet() }
        val addStore = Injekt.get<mihon.domain.extension.interactor.AddExtensionStore>()
        (wanted.manga.map { it to false } + wanted.novel.map { it to true }).forEach { (url, novel) ->
            if (url !in have && withContext(Dispatchers.IO) { addStore(url, isNovel = novel) }.isSuccess) added++
        }
        val js = Injekt.get<eu.kanade.tachiyomi.jsplugin.JsPluginManager>()
        val haveJs = js.repositories.value.map { it.url }.toSet()
        wanted.plugins.filter { it !in haveJs }.forEach { url ->
            withContext(Dispatchers.Main) { js.addRepository(url.substringAfter("://").substringBefore("/").ifBlank { "Repository" }, url) }
            added++
        }
        if (added > 0) runCatching { Injekt.get<eu.kanade.tachiyomi.extension.ExtensionManager>().findAvailableExtensions() }
        return added
    }
}

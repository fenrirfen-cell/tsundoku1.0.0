package eu.kanade.tachiyomi.vault

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tachiyomi.domain.library.model.LibrarySort
import uy.kohesive.injekt.api.get

/**
 * Secret Library sorting, kept apart from the regular library's: each category has its own sort
 * for the private books. Until you sort a category in the Secret Library it starts from the
 * regular one; changing either never changes the other. Stored on this phone only.
 */
object MugiSecretSort {
    private const val PREFS = "mugi_secret_sort"
    private val _sorts = MutableStateFlow<Map<Long, String>>(emptyMap())
    val sorts: StateFlow<Map<Long, String>> = _sorts.asStateFlow()
    @Volatile private var loaded = false

    private fun prefs() = runCatching {
        uy.kohesive.injekt.Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName(PREFS), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val p = prefs() ?: return
        _sorts.value = p.all.mapNotNull { (k, v) -> k.toLongOrNull()?.let { id -> (v as? String)?.let { id to it } } }.toMap()
    }

    fun set(categoryId: Long, sort: LibrarySort) {
        ensureLoaded()
        val s = sort.serialize()
        _sorts.value = _sorts.value + (categoryId to s)
        prefs()?.edit()?.putString(categoryId.toString(), s)?.apply()
    }

    fun get(categoryId: Long, regular: LibrarySort): LibrarySort {
        ensureLoaded()
        return effectiveSort(regular, secret = true, stored = _sorts.value[categoryId])
    }

    /** The sort a category uses in the collection shown (pure, tested). */
    fun effectiveSort(regular: LibrarySort, secret: Boolean, stored: String?): LibrarySort =
        if (secret && !stored.isNullOrEmpty()) LibrarySort.deserialize(stored) else regular
}

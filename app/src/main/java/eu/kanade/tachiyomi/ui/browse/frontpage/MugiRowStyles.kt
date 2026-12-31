package eu.kanade.tachiyomi.ui.browse.frontpage

import androidx.compose.runtime.mutableStateOf
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** The shape a row's books have (owner-approved pictures, Dec 31). Colors, names and buttons are the same in all of them. */
internal enum class MugiStyle(val title: String) {
    BOXES("Boxes"), OPEN("Open"), CARDS("Cards"), POSTERS("Posters"), TILES("Tiles"), DEPTH("3D"), BANDS("Bands"),
    PANELS("Manga panels"), BOOKS("Real books"), ARCHES("Arches"), COLLECTOR("Collector"), MIRROR("Mirror"), MIXED("Big and small"),
}

/** The one or two looks you picked. With two, the rows take turns. One pick for Home, every source's page and AniList. */
internal object MugiRowStyles {
    data class Pick(val first: MugiStyle = MugiStyle.CARDS, val second: MugiStyle? = null) {
        /** The look of the row at this place among the ones you see. */
        fun at(place: Int): MugiStyle = if (second != null && place.coerceAtLeast(0) % 2 == 1) second else first
    }

    /** Pairs that go well together, six at a time. */
    val Pairs = listOf(
        Pick(MugiStyle.POSTERS, MugiStyle.TILES), Pick(MugiStyle.ARCHES, MugiStyle.MIRROR),
        Pick(MugiStyle.COLLECTOR, MugiStyle.PANELS), Pick(MugiStyle.MIXED, MugiStyle.CARDS),
        Pick(MugiStyle.BOOKS, MugiStyle.TILES), Pick(MugiStyle.MIXED, MugiStyle.MIRROR),
        Pick(MugiStyle.POSTERS, MugiStyle.CARDS), Pick(MugiStyle.DEPTH, MugiStyle.OPEN),
        Pick(MugiStyle.PANELS, MugiStyle.POSTERS), Pick(MugiStyle.COLLECTOR, MugiStyle.TILES),
        Pick(MugiStyle.ARCHES, MugiStyle.CARDS), Pick(MugiStyle.BANDS, MugiStyle.BOXES),
    )

    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_row_styles"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    val pick = mutableStateOf(read(runCatching { prefs()?.getString("pick", null) }.getOrNull()))

    fun use(next: Pick) {
        val clean = if (next.second == next.first) next.copy(second = null) else next
        pick.value = clean
        prefs()?.edit()?.putString("pick", write(clean))?.apply()
    }

    fun write(p: Pick) = listOfNotNull(p.first.name, p.second?.name).joinToString("+")

    fun read(text: String?): Pick {
        val both = text.orEmpty().split("+").mapNotNull { n -> MugiStyle.entries.firstOrNull { it.name == n } }
        return Pick(both.getOrNull(0) ?: MugiStyle.CARDS, both.getOrNull(1))
    }
}

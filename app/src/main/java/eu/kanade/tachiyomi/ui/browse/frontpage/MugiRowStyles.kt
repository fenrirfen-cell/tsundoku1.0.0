package eu.kanade.tachiyomi.ui.browse.frontpage

import androidx.compose.runtime.mutableStateOf
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** The shape a row's books have (owner-approved pictures, Dec 31). Colors, names and buttons are the same in all of them. */
internal enum class MugiStyle(val title: String) {
    BOXES("Covers"), OPEN("Covers"), CARDS("Cards"), POSTERS("Posters"), TILES("Tiles"), DEPTH("3D"), BANDS("Covers"),
    PANELS("Manga panels"), BOOKS("Real books"), ARCHES("Arches"), COLLECTOR("Collector"), MIRROR("Mirror"), MIXED("Big and small");

    /** Boxes, Open and Bands became one look (owner-approved, Jan 1); what was saved before still counts. */
    val real: MugiStyle get() = if (this == OPEN || this == BANDS) BOXES else this

    companion object { fun of(name: String?): MugiStyle? = entries.firstOrNull { it.name == name }?.real }
}

/** The one or two looks you picked. With two, the rows take turns. One pick for Home, every source's page and AniList. */
internal object MugiRowStyles {
    data class Pick(val first: MugiStyle = MugiStyle.CARDS, val second: MugiStyle? = null) {
        /** The look of the row at this place among the ones you see. */
        fun at(place: Int): MugiStyle = if (second != null && place.coerceAtLeast(0) % 2 == 1) second else first
    }

    /** The eleven you can pick, in this order. */
    val All = listOf(
        MugiStyle.BOXES, MugiStyle.CARDS, MugiStyle.POSTERS, MugiStyle.TILES, MugiStyle.BOOKS, MugiStyle.DEPTH,
        MugiStyle.PANELS, MugiStyle.MIXED, MugiStyle.COLLECTOR, MugiStyle.ARCHES, MugiStyle.MIRROR,
    )

    /** Ready-made: looks that go well together. */
    val Sets = listOf(
        "Clean" to Pick(MugiStyle.BOXES), "Bookshelf" to Pick(MugiStyle.BOOKS), "Manga page" to Pick(MugiStyle.PANELS, MugiStyle.BOXES),
        "Showroom" to Pick(MugiStyle.DEPTH, MugiStyle.CARDS), "Cinema" to Pick(MugiStyle.POSTERS, MugiStyle.BOXES), "Magazine" to Pick(MugiStyle.MIXED, MugiStyle.BOXES),
        "Collection" to Pick(MugiStyle.COLLECTOR, MugiStyle.TILES), "Gallery" to Pick(MugiStyle.ARCHES, MugiStyle.MIRROR),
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
        val both = text.orEmpty().split("+").mapNotNull { MugiStyle.of(it) }
        return Pick(both.getOrNull(0) ?: MugiStyle.CARDS, both.getOrNull(1)?.takeIf { it != both[0] })
    }
}

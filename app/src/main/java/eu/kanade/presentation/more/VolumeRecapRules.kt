package eu.kanade.presentation.more

/**
 * When a volume's summary may be shown (pure, unit-tested): only when every chapter of that volume is read.
 *
 * A volume's chapters come from Dango's community boundaries (last chapter of each volume) and, when Wikipedia
 * lists the volume's chapters, they must agree — if they don't, the volume stays hidden. "Finished" means each whole
 * chapter number from the volume's first to its last exists in your copy of the book and is marked read; reading a
 * later chapter alone isn't enough (sources number chapters differently). When this can't be established, nothing
 * is shown.
 */
object VolumeRecapRules {
    /** [dango]: volume → its last chapter. [wiki]: volume → first..last chapter, when Wikipedia lists them. */
    fun finishedVolumes(
        chapters: Map<Int, Boolean>,
        dango: Map<Int, Int>,
        wiki: Map<Int, IntRange>,
    ): List<Int> {
        val vols = (dango.keys + wiki.keys).sorted()
        val out = ArrayList<Int>()
        var prevLast: Int? = 0
        for (v in vols) {
            val d = dango[v]
            val w = wiki[v]
            if (d != null && w != null && d != w.last) { prevLast = null; continue } // sources disagree: hidden
            val last = d ?: w?.last ?: run { prevLast = null; null } ?: continue
            val first = w?.first ?: prevLast?.let { it + 1 } ?: run { prevLast = last; null } ?: continue
            if (first > last) { prevLast = last; continue }
            if ((first..last).all { chapters[it] == true }) out += v
            prevLast = last
        }
        return out
    }
}

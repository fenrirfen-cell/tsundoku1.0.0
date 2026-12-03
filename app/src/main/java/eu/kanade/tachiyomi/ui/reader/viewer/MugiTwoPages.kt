package eu.kanade.tachiyomi.ui.reader.viewer

import android.content.res.Configuration

/** MugiVerse: when the reader shows two pages side by side. */
object MugiTwoPages {
    /**
     * [mode] 0 = Auto: a wide screen (600dp+) that's at least nearly square, like an unfolded Fold
     * held normally or a tablet held sideways. 1 = On (any screen at least 480dp wide). 2 = Off.
     */
    fun wanted(mode: Int, config: Configuration): Boolean = wanted(mode, config.screenWidthDp, config.screenHeightDp)

    fun wanted(mode: Int, widthDp: Int, heightDp: Int): Boolean {
        if (widthDp <= 0 || heightDp <= 0) return false
        return when (mode) {
            1 -> widthDp >= 480
            2 -> false
            else -> widthDp >= 600 && widthDp.toFloat() / heightDp >= 0.75f
        }
    }
}

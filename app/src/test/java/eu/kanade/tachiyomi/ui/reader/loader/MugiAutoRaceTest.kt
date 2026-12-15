package eu.kanade.tachiyomi.ui.reader.loader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Owner (Dec 15): Auto opens the first working source; the preferred source breaks a tie. */
class MugiAutoRaceTest {
    @Test
    fun fasterBackupWins() = assertEquals(MugiAutoRace.Winner.BACKUP, MugiAutoRace.pick(mainMs = 2400, backupMs = 600))

    @Test
    fun tieGoesToPreferred() = assertEquals(MugiAutoRace.Winner.MAIN, MugiAutoRace.pick(mainMs = 640, backupMs = 600))

    @Test
    fun failuresFallThrough() {
        assertEquals(MugiAutoRace.Winner.MAIN, MugiAutoRace.pick(800, null))
        assertEquals(MugiAutoRace.Winner.BACKUP, MugiAutoRace.pick(null, 800))
        assertNull(MugiAutoRace.pick(null, null))
    }
}

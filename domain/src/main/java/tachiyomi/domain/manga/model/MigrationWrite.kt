package tachiyomi.domain.manga.model

import tachiyomi.domain.chapter.model.ChapterUpdate
import tachiyomi.domain.track.model.Track

/**
 * MugiVerse: every database change of one book migration, applied in a single transaction by
 * [tachiyomi.domain.manga.repository.MangaRepository.applyMigration]. Either all of it lands or
 * none of it does, so a failure leaves the original book exactly as it was.
 */
data class MigrationWrite(
    val chapterUpdates: List<ChapterUpdate>,
    val history: List<HistoryWrite>,
    /** Category ids for the new book, or null to leave its categories alone. */
    val categoryIds: List<Long>?,
    val targetId: Long,
    val tracks: List<Track>,
    /** When replacing: the old book whose history rows are cleared (they moved to the new chapters). */
    val clearHistoryOfMangaId: Long?,
    val mangaUpdates: List<MangaUpdate>,
) {
    data class HistoryWrite(val chapterId: Long, val readAt: Long, val timeRead: Long)
}

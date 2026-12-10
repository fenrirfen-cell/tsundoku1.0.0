package eu.kanade.presentation.reader

import kotlin.math.floor

/**
 * MugiVerse chapter ending — the decisions, kept free of Android so they are unit tested
 * (`MugiChapterEndStateTest`). The panel ([MugiChapterEnd]) only draws what these return.
 *
 * The ending shown is independent of library state: saving, undoing or changing folder never changes it.
 */
object MugiChapterEndState {

    enum class Ending {
        /** A next readable chapter exists. */
        NEXT,

        /** Latest known chapter of an ongoing story. */
        CAUGHT_UP,

        /** Confirmed completed story and its final canonical chapter was just read. */
        STORY_COMPLETE,

        /** Anything we can't confirm: unknown status, source trouble, filtered/missing chapters, no trusted total. */
        UNKNOWN,
    }

    /** SManga status values (copied so this file stays plain Kotlin). */
    const val STATUS_UNKNOWN = 0L
    const val STATUS_ONGOING = 1L
    const val STATUS_COMPLETED = 2L
    const val STATUS_LICENSED = 3L
    const val STATUS_PUBLISHING_FINISHED = 4L
    const val STATUS_CANCELLED = 5L
    const val STATUS_ON_HIATUS = 6L

    /**
     * Everything already on the phone that bears on the ending. Nothing here may come from a network call made
     * at chapter end.
     *
     * @param hasNext the reader has a next chapter to go to.
     * @param finishedNumber chapter number of the chapter just finished (negative = unnumbered).
     * @param highestKnownNumber highest chapter number in the book's saved chapter list, filtered or not
     *   (null when the list couldn't be read).
     * @param sourceStatus the source's publication status (SManga status).
     * @param sourceTrouble the source is paused, needs a login, or its last health check failed for real.
     * @param trustedCompleted a trusted catalog (cached work info) says the work is completed; null = it says nothing.
     * @param trustedTotal the work's total chapter count from a tracker or cached catalog info; null = unknown.
     */
    data class Facts(
        val hasNext: Boolean,
        val finishedNumber: Double,
        val highestKnownNumber: Double?,
        val sourceStatus: Long,
        val sourceTrouble: Boolean = false,
        val trustedCompleted: Boolean? = null,
        val trustedTotal: Int? = null,
    )

    fun decide(f: Facts): Ending {
        if (f.hasNext) return Ending.NEXT
        // without a number we can't say where in the story this chapter sits
        if (f.finishedNumber < 0) return Ending.UNKNOWN
        // the chapter list couldn't be read, or it holds later chapters the reader can't reach (scanlator
        // filter, duplicates, a gap): not the end of anything we can name
        val highest = f.highestKnownNumber ?: return Ending.UNKNOWN
        if (highest > f.finishedNumber) return Ending.UNKNOWN
        if (f.sourceTrouble) return Ending.UNKNOWN

        val sourceDone = f.sourceStatus == STATUS_COMPLETED || f.sourceStatus == STATUS_PUBLISHING_FINISHED
        val sourceOngoing = f.sourceStatus == STATUS_ONGOING || f.sourceStatus == STATUS_ON_HIATUS
        val finishedWhole = floor(f.finishedNumber).toInt()

        return when {
            // the source and a trusted catalog disagree: say nothing we can't stand behind
            sourceOngoing && f.trustedCompleted == true -> Ending.UNKNOWN
            sourceDone && f.trustedCompleted == false -> Ending.UNKNOWN
            // completed AND we know which chapter is the last one AND it's this one
            sourceDone || f.trustedCompleted == true -> {
                val total = f.trustedTotal?.takeIf { it > 0 } ?: return Ending.UNKNOWN
                if (finishedWhole >= total) Ending.STORY_COMPLETE else Ending.UNKNOWN
            }
            // ongoing: a trusted total beyond this chapter means chapters are missing here, not "caught up"
            sourceOngoing -> {
                val total = f.trustedTotal?.takeIf { it > 0 }
                if (total != null && finishedWhole < total) Ending.UNKNOWN else Ending.CAUGHT_UP
            }
            // unknown, licensed, cancelled: never "caught up" nor "complete"
            else -> Ending.UNKNOWN
        }
    }

    /** How the reader moves on, from the ACTIVE reader layout (never the book's category). */
    enum class Direction {
        /** Webtoon / continuous vertical scroll, scrolling novels. */
        VERTICAL_SCROLL,

        /** Vertical pager: swipe up. */
        VERTICAL_PAGED,

        /** Right-to-left pages: next content is on the left; the finger swipes right. */
        RTL,

        /** Left-to-right pages (and paged novels): next content is on the right; the finger swipes left. */
        LTR,
    }

    /** The small hint under "Next · Chapter N". */
    fun cueText(d: Direction): String = when (d) {
        Direction.VERTICAL_SCROLL -> "Scroll down to continue"
        Direction.VERTICAL_PAGED -> "Swipe up to continue"
        Direction.RTL -> "Swipe right to continue"
        Direction.LTR -> "Swipe left to continue"
    }

    /** Where the arrow sits and points: before the label pointing left (RTL), after it pointing right (LTR), down otherwise. */
    enum class Arrow { LEFT_BEFORE, RIGHT_AFTER, DOWN_AFTER }

    fun arrow(d: Direction): Arrow = when (d) {
        Direction.RTL -> Arrow.LEFT_BEFORE
        Direction.LTR -> Arrow.RIGHT_AFTER
        Direction.VERTICAL_SCROLL, Direction.VERTICAL_PAGED -> Arrow.DOWN_AFTER
    }

    // ------------------------------------------------------------------ library prompt (save / undo)

    /**
     * A save made from the chapter-end prompt in this app session, so the "In your library" + Undo state survives
     * the webtoon list recycling the panel, rotation and re-binding. Never written to disk: after a restart the
     * book is simply saved (historic membership), with no Undo.
     */
    data class PromptSave(val profile: String, val mangaId: Long, val categoryIds: List<Long>)

    private val saves = LinkedHashMap<String, PromptSave>()

    private fun key(profile: String, mangaId: Long) = "$profile/$mangaId"

    @Synchronized
    fun recordSave(s: PromptSave) {
        saves[key(s.profile, s.mangaId)] = s
        // bounded: a reading session only ever needs a handful
        while (saves.size > 64) saves.remove(saves.keys.first())
    }

    @Synchronized
    fun promptSave(profile: String, mangaId: Long): PromptSave? = saves[key(profile, mangaId)]

    @Synchronized
    fun updateFolders(profile: String, mangaId: Long, categoryIds: List<Long>) {
        saves[key(profile, mangaId)]?.let { saves[key(profile, mangaId)] = it.copy(categoryIds = categoryIds) }
    }

    @Synchronized
    fun forget(profile: String, mangaId: Long) {
        saves.remove(key(profile, mangaId))
    }

    @Synchronized
    internal fun clearForTests() = saves.clear()

    /**
     * The add-to-library offer starts from chapter 2 onward (owner-approved): never after the first chapter. A
     * numbered chapter counts by its number (2, 2.5, 3 … yes; 0, 1, 1.5 no); an unnumbered one by its place in the
     * book (second from the start or later). Unknown place → no offer.
     */
    fun fromSecondChapter(chapterNumber: Double, positionFromStart: Int?): Boolean =
        if (chapterNumber >= 0) chapterNumber >= 2.0 else (positionFromStart ?: -1) >= 1

    /** What the library row shows. */
    enum class Row {
        /** Nothing: already saved before (historic), dismissed, prompts off, private, incognito. Takes no space. */
        NONE,

        /** Unsaved and eligible: Add to library / Choose folder + Not now. */
        OFFER,

        /** Saved by THIS prompt in this session: folder selector + Undo. */
        SAVED_HERE,
    }

    /**
     * @param favorite the book is in the library right now.
     * @param savedHere this prompt saved it in this session (and it's still the same profile).
     * @param eligible the existing prompt rules allow an offer (Mugi host, prompts on, not dismissed,
     *   not incognito, not private, not a private context).
     */
    fun row(favorite: Boolean, savedHere: Boolean, eligible: Boolean): Row = when {
        favorite && savedHere -> Row.SAVED_HERE
        favorite -> Row.NONE
        eligible -> Row.OFFER
        else -> Row.NONE
    }

    /**
     * Undo removes only what this prompt added: allowed only for a save recorded here, in the same profile, while
     * the book is still in the library.
     */
    fun mayUndo(save: PromptSave?, activeProfile: String, mangaId: Long, favoriteNow: Boolean): Boolean =
        save != null && save.mangaId == mangaId && save.profile == activeProfile && favoriteNow

    /**
     * WebView novel reader: chapter HTML comes from third-party sources, so a tap reported by the page counts only
     * with this page's token AND within [windowMs] after a real finger lift seen natively on the WebView.
     */
    fun webTapAccepted(pageToken: String, expected: String, nowMs: Long, lastTouchUpMs: Long, windowMs: Long = 1_500): Boolean =
        expected.isNotEmpty() && pageToken == expected && lastTouchUpMs > 0 && nowMs - lastTouchUpMs in 0..windowMs

    @Volatile private var controlTapAt = -1L

    /** A tap landed on one of the ending's own controls (buttons, Next line). */
    fun markControlTap(nowMs: Long) { controlTapAt = nowMs }

    /**
     * The readers' tap zones see every touch, including taps on the ending's buttons. Right after such a tap the
     * zone action is skipped once, so "Not now" over a "next" zone doesn't also turn the page. Zones elsewhere and
     * at any other time are unchanged.
     */
    fun tapZoneSuppressed(nowMs: Long, windowMs: Long = 800): Boolean {
        val at = controlTapAt
        return at >= 0 && nowMs - at in 0..windowMs
    }

    internal fun resetTapsForTests() { controlTapAt = -1L }

    /** A save/undo started in one profile must not land (or redraw) after a profile switch. */
    fun stillSameProfile(startedIn: String, activeNow: String): Boolean = startedIn == activeNow
}

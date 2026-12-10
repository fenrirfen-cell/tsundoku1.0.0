package mihon.domain.migration

/**
 * MugiVerse: what the bulk-migration summary says about one book, kept pure so it can be tested.
 * A book is pre-ticked only when nothing is doubtful; anything uncertain must be ticked by hand, so
 * no book silently moves to a different edition.
 */
object BulkMigrationReview {
    data class Assessment(
        /** Reasons the replacement may be a different work or edition. */
        val identity: List<String>,
        /** Chapters or progress that won't carry over. */
        val problems: List<String>,
        /** Set when the book must not be migrated at all (Secret Library). */
        val blocked: String?,
    ) {
        val uncertain get() = identity.isNotEmpty()
        val includedByDefault get() = blocked == null && identity.isEmpty()
    }

    private fun norm(t: String) = t.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()

    fun sameTitle(a: String, alsoKnownAs: List<String>, b: String): Boolean {
        val y = norm(b)
        if (y.isEmpty()) return false
        return (listOf(a) + alsoKnownAs).map(::norm).any { x -> x.isNotEmpty() && (x == y || (x.length >= 6 && y.contains(x)) || (y.length >= 6 && x.contains(y))) }
    }

    fun assess(
        currentTitle: String,
        currentAltTitles: List<String>,
        targetTitle: String,
        currentNovel: Boolean,
        targetNovel: Boolean,
        a: MigrationAlignment.Result,
        blockedReason: String?,
    ): Assessment {
        val identity = buildList {
            if (!sameTitle(currentTitle, currentAltTitles, targetTitle)) add("Different title: \"$targetTitle\"")
            if (currentNovel != targetNovel) add(if (currentNovel) "The replacement is a comic, not a novel" else "The replacement is a novel, not a comic")
            val readBefore = a.readBefore
            if (readBefore >= 3 && a.readCarried * 2 < readBefore) add("Most read chapters don't line up (another edition?)")
        }
        val problems = buildList {
            a.readUnmatched.size.takeIf { it > 0 }?.let { add("$it read or started chapters have no reliable match") }
            a.restartedInProgress.size.takeIf { it > 0 }?.let { add("$it unfinished chapters reopen at their start") }
            if (a.split > 0 || a.merged > 0) add("Chapters split or joined: ${a.split + a.merged}")
            if (a.renumbered > 0) add("${a.renumbered} chapters renumbered (titles agree)")
        }
        return Assessment(identity, problems, blockedReason)
    }
}

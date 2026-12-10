package mihon.domain.migration

/**
 * MugiVerse: the Secret Library rule for a migration, kept pure so it can be tested.
 *
 * A private book's replacement must be private before it can appear anywhere. If the replacement
 * is already a regular (public) library book, migrating would merge private reading into a book
 * everyone sees, so the migration is refused.
 */
object MigrationPrivacy {
    sealed interface Decision {
        /** Nothing private involved, or the replacement is private already. */
        data object Proceed : Decision
        /** Flag the replacement private (and confirm it's saved) before anything else. */
        data object FlagTargetFirst : Decision
        data object Refuse : Decision
    }

    fun decide(currentPrivate: Boolean, targetFavorite: Boolean, targetPrivate: Boolean): Decision = when {
        !currentPrivate -> Decision.Proceed
        targetPrivate -> Decision.Proceed
        targetFavorite -> Decision.Refuse
        else -> Decision.FlagTargetFirst
    }

    /** After a failed migration: the flag added for it is removed only if the replacement never joined the library. */
    fun removeFlagAfterFailure(flaggedForThis: Boolean, targetNowFavorite: Boolean?): Boolean =
        flaggedForThis && targetNowFavorite == false
}

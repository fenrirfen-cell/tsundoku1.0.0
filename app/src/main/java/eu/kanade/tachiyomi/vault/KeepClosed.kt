package eu.kanade.tachiyomi.vault

/**
 * Keep closed (owner, Dec 28): what stays closed until you open it, and how it opens. Opening one opens all of it.
 * Only the rules are here, so they can be tested; Vault keeps the state.
 */
object KeepClosed {
    enum class What { OFF, UPDATES, LIBRARY_AND_UPDATES }
    enum class How { TAP, PIN }

    /** Pages, by what they would give away. */
    enum class Page {
        LIBRARY,
        /** New, History and Calendar. */
        UPDATES,
        /** Made from what you read or follow: downloads, statistics, duplicates, sorting, tracking, recent searches. */
        ABOUT_YOU,
        /** Where these locks are set: never open to someone who can't open the rest. */
        LOCKS,
        /** Sources, settings, extensions, a book's page you opened yourself. */
        OPEN,
    }

    data class Choice(val what: What = What.OFF, val how: How = How.TAP)

    fun closed(choice: Choice, opened: Boolean, page: Page): Boolean = !opened && when (choice.what) {
        What.OFF -> false
        What.UPDATES -> page == Page.UPDATES || page == Page.LOCKS
        What.LIBRARY_AND_UPDATES -> page != Page.OPEN
    }

    /** Parts of the Library that say the same as History. */
    fun hidesContinueReading(choice: Choice, opened: Boolean) = !opened && choice.what != What.OFF

    /** "In Library" marks, rows made from what you read. */
    fun hidesLibraryMarks(choice: Choice, opened: Boolean) = !opened && choice.what == What.LIBRARY_AND_UPDATES

    /** Cinema and Worlds leave out reading. */
    fun hidesReadingElsewhere(choice: Choice, opened: Boolean) = hidesContinueReading(choice, opened)

    /** Names in notifications: someone else can read those without opening the app at all. */
    fun hidesNames(choice: Choice) = choice.what != What.OFF && choice.how == How.PIN

    /** The phone's home screen: never while something is kept closed. */
    fun hidesWidget(choice: Choice) = choice.what != What.OFF

    /** With a PIN, changing or turning it off asks for the PIN, unless it was just given. */
    fun asksBeforeChange(now: Choice, next: Choice, justVerified: Boolean) = now.what != What.OFF && now.how == How.PIN && next != now && !justVerified

    /** What people had before beta 80. */
    fun from(locked: Boolean, cover: Boolean): Choice = when {
        locked -> Choice(What.LIBRARY_AND_UPDATES, How.PIN)
        cover -> Choice(What.LIBRARY_AND_UPDATES, How.TAP)
        else -> Choice()
    }
}

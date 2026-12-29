package tachiyomi.presentation.widget

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * What the Updates widget may show on the phone's own home screen, where anyone can look. Set by the app at its start:
 * this part doesn't know about the Library's lock or the Private Library.
 */
object WidgetPrivacy {
    /** The Library is kept closed (one tap or a lock): no books at all, also while it's open in the app. */
    @Volatile var closed: () -> Boolean = { false }

    /** Never on the widget, whatever else is on. */
    @Volatile var isPrivate: (mangaId: Long) -> Boolean = { false }

    /** Goes up when one of these changes: the widget is drawn again. */
    val changed = MutableStateFlow(0)
}

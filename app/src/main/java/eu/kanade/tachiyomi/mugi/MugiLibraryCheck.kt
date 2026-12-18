package eu.kanade.tachiyomi.mugi

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owner Dec 18: pulling down the Library checks your books for new chapters and shows how it's going and what it
 * found. The update job reports here (same process); the Library shows it only for a check started by a pull.
 */
object MugiLibraryCheck {
    sealed interface State {
        data object Idle : State
        data class Checking(val done: Int, val total: Int) : State
        data class Done(val newChapters: Int, val books: Int, val failed: Int, val at: Long) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    /** True from a pull until its result has been shown (scheduled checks stay quiet). */
    @Volatile var requested = false

    fun pulled() {
        requested = true
        _state.value = State.Checking(0, 0)
    }

    fun started(total: Int) { if (requested) _state.value = State.Checking(0, total) }

    fun progress(done: Int, total: Int) { if (requested) _state.value = State.Checking(done, total) }

    fun finished(newChapters: Int, books: Int, failed: Int) {
        if (!requested) return
        requested = false
        _state.value = State.Done(newChapters, books, failed, System.currentTimeMillis())
    }

    /** A pull that couldn't start (a check was already running): show the running check. */
    fun alreadyRunning() { if (_state.value is State.Idle) _state.value = State.Checking(0, 0) }

    fun dismiss() { _state.value = State.Idle; requested = false }
}

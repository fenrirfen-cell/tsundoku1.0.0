package eu.kanade.tachiyomi.vault

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.fragment.app.FragmentActivity
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.isAuthenticationSupported
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.startAuthentication
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.suspendCancellableCoroutine
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.coroutines.resume

/**
 * MugiVerse Captain's Vault (the Private Library).
 *
 * Books moved here keep their ids, progress, downloads and categories: only a private flag is
 * kept (in the app's own preferences). While the vault is locked, private books are left out of
 * every list (library, history, updates, Continue, stats, Surprise Me, notifications). The
 * unlock lives in memory only and ends when the app goes to the background.
 *
 * This is privacy on the screen, not encryption.
 */
object Vault {
    private const val PREFS = "mugi_vault"
    private val prefs: SharedPreferences by lazy {
        // each profile keeps its own private books and lock settings (the owner keeps the original file)
        val app = Injekt.get<Application>()
        app.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileStore.scopedPrefsName(app, PREFS), Context.MODE_PRIVATE)
    }

    /* ───── Silent Reveal (one unified library) ─────
     * Private books live in the same library as everything else, flagged private. Locked (the
     * default every time the app starts): only public books show anywhere. A verified reveal
     * merges private books back into their own categories for this session; the same hold (or
     * any lock) conceals them again at once. The reveal is memory only. */

    /** How the reveal is shown: the hologram capsule over the compass, the original vault/cabinet doors, or nothing. */
    enum class RevealAnimation(val label: String) { HOLOGRAM("Hologram"), VAULT("Vault doors"), NONE("No animation") }

    val revealAnimation = MutableStateFlow(RevealAnimation.HOLOGRAM)

    /** Hold the compass in the Read library to reveal or conceal. Off: use Privacy & Safety. */
    val revealGesture = MutableStateFlow(true)

    /**
     * Master switch for Silent Reveal (Read Privacy). Off: the compass hold can't reveal private books;
     * if they're showing, they stay until the session ends and one last hold still hides them.
     * The Show / Hide button in Read Privacy keeps working. Your hold and animation choices are kept.
     */
    val silentRevealEnabled = MutableStateFlow(true)

    /**
     * Private Library mode keeps the screen out of screenshots, recordings and the recent-apps preview,
     * on every Read page, for as long as it's on. This switch lets screen recordings through (to record
     * a problem); off by default (owner Dec 17).
     */
    val allowRecording = MutableStateFlow(false)

    fun setAllowRecording(on: Boolean) {
        allowRecording.value = on
        prefs.edit().putBoolean("allow_private_recording", on).apply()
    }

    fun setSilentRevealEnabled(on: Boolean) {
        silentRevealEnabled.value = on
        prefs.edit().putBoolean("silent_reveal_enabled", on).apply()
    }

    /** How a reveal is verified: the phone's own prompt, or a MugiVerse PIN typed in the hologram. */
    enum class VerifyMethod(val label: String) { PHONE("Phone (fingerprint, face or PIN)"), APP_PIN("MugiVerse PIN in the hologram") }

    val verifyMethod = MutableStateFlow(VerifyMethod.PHONE)

    fun setVerifyMethod(m: VerifyMethod) {
        if (m == VerifyMethod.APP_PIN && !hasAppPin()) return
        verifyMethod.value = m
        prefs.edit().putString("verify_method", m.name).apply()
    }

    /* ── Recently verified: no second prompt within a few minutes (cleared by every lock) ── */
    const val RECENT_VERIFY_MS = 5 * 60 * 1000L
    @Volatile private var verifiedAt = 0L

    private fun now() = android.os.SystemClock.elapsedRealtime()
    private fun markVerified() { verifiedAt = now() }
    fun recentlyVerified(): Boolean = verifiedAt != 0L && now() - verifiedAt in 0..RECENT_VERIFY_MS

    /* ── MugiVerse PIN (optional): stored only as a salted PBKDF2 hash, per profile ── */
    private const val PIN_ITER = 120_000
    @Volatile private var pinLockedUntil = 0L
    @Volatile private var pinWaitChecked = false

    /** Wrong tries since the last right one. Kept on the phone: closing the app must not give new tries. */
    private fun pinFails(): Int = prefs.getInt("app_pin_fails", 0)
    private fun setPinFails(n: Int) { prefs.edit().putInt("app_pin_fails", n).commit() }

    /** How many digits the PIN has (the keypad shows that many dots and checks at the last one). */
    fun appPinLength(): Int = prefs.getInt("app_pin_len", 0)

    fun hasAppPin(): Boolean = prefs.getString("app_pin_hash", null) != null

    fun setAppPin(pin: String): Boolean {
        if (!isValidPin(pin)) return false
        val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString("app_pin_salt", android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP))
            .putString("app_pin_hash", android.util.Base64.encodeToString(pinHash(pin, salt), android.util.Base64.NO_WRAP))
            .putInt("app_pin_len", pin.length)
            .remove("app_pin_fails")
            .apply()
        pinLockedUntil = 0L
        return true
    }

    fun clearAppPin() {
        prefs.edit().remove("app_pin_hash").remove("app_pin_salt").remove("app_pin_len").remove("app_pin_fails").apply()
        pinLockedUntil = 0L
        if (verifyMethod.value == VerifyMethod.APP_PIN) setVerifyMethod(VerifyMethod.PHONE)
    }

    /** Seconds left before another PIN try is allowed (0 = allowed). */
    fun pinWaitSeconds(): Int {
        if (!pinWaitChecked) {
            // the app was closed or the phone restarted in between: the wait starts over, whatever the clock says
            pinWaitChecked = true
            PinRule.waitAfterStart(pinFails()).let { if (it > 0) pinLockedUntil = maxOf(pinLockedUntil, now() + it) }
        }
        return ((pinLockedUntil - now()).coerceAtLeast(0L) + 999L).div(1000L).toInt()
    }

    /** Checks a typed PIN (constant-time compare; after 5 wrong tries every next one has to wait, longer each time). */
    fun checkAppPin(pin: String): Boolean {
        if (pinWaitSeconds() > 0) return false
        val hash = prefs.getString("app_pin_hash", null) ?: return false
        val salt = prefs.getString("app_pin_salt", null) ?: return false
        val ok = runCatching {
            java.security.MessageDigest.isEqual(
                pinHash(pin, android.util.Base64.decode(salt, android.util.Base64.NO_WRAP)),
                android.util.Base64.decode(hash, android.util.Base64.NO_WRAP),
            )
        }.getOrDefault(false)
        if (ok) {
            if (pinFails() > 0) setPinFails(0)
        } else {
            val fails = pinFails() + 1
            setPinFails(fails)
            pinLockedUntil = now() + PinRule.wait(fails)
        }
        return ok
    }

    fun isValidPin(pin: String) = pin.length in 4..8 && pin.all { it.isDigit() }

    private fun pinHash(pin: String, salt: ByteArray): ByteArray {
        val spec = javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, PIN_ITER, 256)
        return javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    fun setRevealAnimation(a: RevealAnimation) { revealAnimation.value = a; prefs.edit().putString("reveal_animation", a.name).apply() }
    fun setRevealGesture(on: Boolean) { revealGesture.value = on; prefs.edit().putBoolean("reveal_gesture", on).apply() }

    /** Changes on every lock, so a late authentication result from before it can't reveal anything. */
    @Volatile private var revealGeneration = 0L

    /** Private books are shown right now (a verified reveal this session, Read not locked). */
    val revealed: StateFlow<Boolean> get() = unlocked

    /** Hides private books again immediately (no authentication needed to conceal). */
    fun conceal() {
        // hiding books yourself isn't a lock: the "recently verified" window stays
        revealGeneration++
        _pass.value = null
        _vaultGrant.value = false
        refresh()
    }

    private val _secretView = MutableStateFlow(false)

    /**
     * Secret Reading: after a verified reveal the Read library shows ONE collection at a time, the
     * private books (secret) or the regular ones (normal). The corner bookmark switches between them.
     * Always false while locked; every lock turns it off in the same call, before anything redraws.
     */
    val secretView: StateFlow<Boolean> = _secretView.asStateFlow()

    private val _sessionGen = MutableStateFlow(0L)

    /** Changes on every reveal and every lock: work started in an older session must not commit. */
    val sessionGen: StateFlow<Long> = _sessionGen.asStateFlow()

    /** Switches the collection shown (only while revealed; ignored when locked). Returns whether it switched. */
    fun setSecretView(on: Boolean, expectedGen: Long = _sessionGen.value): Boolean {
        if (expectedGen != _sessionGen.value) return false
        if (on && !_unlocked.value) return false
        _secretView.value = on && _unlocked.value
        return true
    }

    private val _privateIds = MutableStateFlow<Set<Long>>(emptySet())
    /** Every private book (the regular library always leaves these out). */
    val privateIds: StateFlow<Set<Long>> = _privateIds.asStateFlow()

    /** Level 2, Captain's Vault: this session's own grant (memory only). */
    private val _vaultGrant = MutableStateFlow(false)

    /** Level 1, Captain's Quarters: this session's grant for the whole Read mode (memory only). */
    private val _quartersGrant = MutableStateFlow(false)

    private val _unlocked = MutableStateFlow(false)
    /** True when the private books may be shown: the vault was unlocked, or it isn't protected. */
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    private val _readLocked = MutableStateFlow(false)
    /** True while Captain's Quarters is on and not unlocked: nothing from Read may be shown. */
    val readLockedFlow: StateFlow<Boolean> = _readLocked.asStateFlow()

    /** Level 1: protect the entire Read mode (Captain's Quarters). */
    val lockEntireRead = MutableStateFlow(false)

    /* ── Library cover (owner, Dec 23): a picture over the Library that one tap opens. It keeps the Library from being
     * seen by accident; it isn't a lock. Never on together with the lock. ── */

    /** What stands in front of the Library. */
    enum class LibraryDoor(val label: String) { OFF("Off"), COVER("Cover"), LOCK("Lock") }

    val libraryCover = MutableStateFlow(false)
    @Volatile private var coverOpened = false
    @Volatile private var coverAwayAt = 0L
    private val _covered = MutableStateFlow(false)
    /** The cover is closed right now: nothing of the Library may be on screen. */
    val coveredFlow: StateFlow<Boolean> = _covered.asStateFlow()

    /* ── Keep closed (owner, Dec 28): what stays closed and how it opens; the rules are in [KeepClosed] ── */
    val keepClosed = MutableStateFlow(KeepClosed.Choice())
    private val _closed = MutableStateFlow(false)

    /** Something is kept closed and hasn't been opened. Which pages: [KeepClosed.closed]. */
    val closedFlow: StateFlow<Boolean> = _closed.asStateFlow()

    fun isClosed(page: KeepClosed.Page): Boolean {
        ensureLoaded()
        return KeepClosed.closed(keepClosed.value, !_closed.value, page)
    }

    /** Chosen from inside: this visit stays open. */
    fun setKeepClosed(c: KeepClosed.Choice) {
        ensureLoaded()
        applyChoice(c)
        prefs.edit()
            .putString("closed_what", c.what.name).putString("closed_how", c.how.name)
            // what beta 79 reads, for anyone going back to it
            .putBoolean("lock_entire_read", lockEntireRead.value).putBoolean("library_cover", libraryCover.value)
            .apply()
        coverOpened = true
        _quartersGrant.value = true
        refresh()
    }

    private fun applyChoice(c: KeepClosed.Choice) {
        keepClosed.value = c
        val all = c.what == KeepClosed.What.LIBRARY_AND_UPDATES
        lockEntireRead.value = all && c.how == KeepClosed.How.PIN
        libraryCover.value = all && c.how == KeepClosed.How.TAP
    }

    /** "In Library" marks and rows made from what you read are left out right now. */
    fun hidesLibraryMarks(): Boolean {
        ensureLoaded()
        return KeepClosed.hidesLibraryMarks(keepClosed.value, !_closed.value)
    }

    /** Closes it right now. */
    fun closeNow() { if (keepClosed.value.how == KeepClosed.How.PIN) lockRead() else closeCover() }

    fun libraryDoor(): LibraryDoor = if (lockEntireRead.value) LibraryDoor.LOCK else if (libraryCover.value) LibraryDoor.COVER else LibraryDoor.OFF

    fun setLibraryDoor(d: LibraryDoor) {
        setKeepClosed(KeepClosed.from(locked = d == LibraryDoor.LOCK, cover = d == LibraryDoor.COVER))
    }

    fun openCover() { coverOpened = true; refresh() }
    fun closeCover() { coverOpened = false; refresh() }

    /** Reading stays out of Cinema and Worlds: the Library is locked or its cover is closed. */
    fun readHidden(): Boolean {
        ensureLoaded()
        return _closed.value
    }

    /** Leaving MugiVerse itself (another app, screen off); going to Cinema or Shorts doesn't count. */
    private fun coverAway() { if (coverAwayAt == 0L) coverAwayAt = now() }

    private fun coverReturn() {
        val at = coverAwayAt
        coverAwayAt = 0L
        if (LibraryCoverRule.closes(at, now(), readerActive)) closeCover()
    }

    /** Level 2: ask before opening the Private Library (Captain's Vault). */
    val protectPrivateLibrary = MutableStateFlow(false)
    val lockOnBackground = MutableStateFlow(true)
    val hideNotifications = MutableStateFlow(true)

    /**
     * Auto-lock timers, in seconds away from the Library (0 = immediately, -1 = manually only).
     * [lockTimeout] = the Library (Read) lock; [vaultTimeout] = the Secret Library. Independent.
     * "Away" = screen off, another app, or Cinema; folding/unfolding is not leaving.
     */
    val lockTimeout = MutableStateFlow(300)
    val vaultTimeout = MutableStateFlow(0)
    val timeoutChoices = listOf(
        0 to "Immediately", 60 to "After 1 minute", 300 to "After 5 minutes", 600 to "After 10 minutes",
        900 to "After 15 minutes", 1800 to "After 30 minutes", 3600 to "After 1 hour", 7200 to "After 2 hours",
        14400 to "After 4 hours", -1 to "Manually only",
    )
    /** Older saved values (30 s, 2 min) move to the next longer choice, never shorter. */
    private fun normalizeTimeout(t: Int): Int = if (t < 0) -1 else timeoutChoices.map { it.first }.filter { it >= 0 }.sorted().firstOrNull { it >= t } ?: 14400

    /** Also lock when you briefly leave while a chapter is open (off: a quick app switch while reading doesn't ask again). */
    val lockWhileReading = MutableStateFlow(false)

    /** Switching to Watch or Ani-Drama waits for the same timer (off: switching locks Read at once). */
    val switchWaits = MutableStateFlow(false)
    private var switchedAt = 0L

    /** Set by the reader while a chapter is open. */
    @Volatile var readerActive = false
    private var backgroundAt = 0L

    /** Collector's-edition books on the shelves (off = the ornate tomes, as before). */
    val collectorBooks = MutableStateFlow(true)

    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        runCatching {
            _privateIds.value = prefs.getStringSet("private_ids", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
            lockEntireRead.value = prefs.getBoolean("lock_entire_read", false)
            libraryCover.value = prefs.getBoolean("library_cover", false)
            val what = prefs.getString("closed_what", null)?.let { n -> KeepClosed.What.entries.firstOrNull { it.name == n } }
            val how = prefs.getString("closed_how", null)?.let { n -> KeepClosed.How.entries.firstOrNull { it.name == n } }
            applyChoice(if (what != null && how != null) KeepClosed.Choice(what, how) else KeepClosed.from(lockEntireRead.value, libraryCover.value))
            lockOnBackground.value = prefs.getBoolean("lock_on_background", true)
            hideNotifications.value = prefs.getBoolean("hide_notifications", true)
            // older installs only had "lock when leaving app" on / off
            lockTimeout.value = normalizeTimeout(if (prefs.contains("lock_timeout")) prefs.getInt("lock_timeout", 120) else if (lockOnBackground.value) 120 else -1)
            vaultTimeout.value = normalizeTimeout(prefs.getInt("vault_timeout", 0))
            lockWhileReading.value = prefs.getBoolean("lock_while_reading", false)
            switchWaits.value = prefs.getBoolean("switch_waits", false)
            collectorBooks.value = prefs.getBoolean("collector_books", true)
            revealAnimation.value = runCatching { RevealAnimation.valueOf(prefs.getString("reveal_animation", null) ?: "HOLOGRAM") }.getOrDefault(RevealAnimation.HOLOGRAM)
            revealGesture.value = prefs.getBoolean("reveal_gesture", true)
            silentRevealEnabled.value = prefs.getBoolean("silent_reveal_enabled", true)
            allowRecording.value = prefs.getBoolean("allow_private_recording", false)
            verifyMethod.value = runCatching { VerifyMethod.valueOf(prefs.getString("verify_method", null) ?: "PHONE") }.getOrDefault(VerifyMethod.PHONE)
                .let { if (it == VerifyMethod.APP_PIN && prefs.getString("app_pin_hash", null) == null) VerifyMethod.PHONE else it }
            // Before the two levels existed the vault always asked: keep that for anyone with private books.
            protectPrivateLibrary.value = if (prefs.contains("protect_private_library")) {
                prefs.getBoolean("protect_private_library", false)
            } else {
                _privateIds.value.isNotEmpty()
            }
        }
        refresh()
    }

    /** Recomputes the derived states from the settings and the two in-memory grants. */
    /** Set by the host app: told whenever Read becomes locked or unlocked (to drop or reload reading elsewhere). */
    var onReadLockChanged: ((locked: Boolean) -> Unit)? = null

    private fun refresh() {
        val quartersLocked = lockEntireRead.value && !_quartersGrant.value
        val covered = libraryCover.value && !lockEntireRead.value && !coverOpened
        val choice = keepClosed.value
        val closed = choice.what != KeepClosed.What.OFF && !(if (choice.how == KeepClosed.How.PIN) _quartersGrant.value else coverOpened)
        val before = _closed.value
        _readLocked.value = quartersLocked
        _covered.value = covered
        _closed.value = closed
        if (before != closed) runCatching { onReadLockChanged?.invoke(closed) }
        // Silent Reveal: private books show only during a reveal session (public-only by default),
        // and never while the whole of Read is locked
        val open = !quartersLocked && _vaultGrant.value
        val wasOpen = _unlocked.value
        if (!open) {
            // the privacy boundary: the secret collection goes away before the lock is visible
            _secretView.value = false
        }
        if (open != wasOpen) _sessionGen.value = _sessionGen.value + 1
        _unlocked.value = open
        // a fresh reveal opens the secret collection (the bookmark switches back to the regular one)
        if (open && !wasOpen) _secretView.value = true
    }

    /** What the Read library shows right now (shared by the grid, counts, chips, Continue Reading and History). */
    val libraryView: kotlinx.coroutines.flow.Flow<LibraryView> by lazy {
        ensureLoaded()
        combine(_privateIds, _unlocked, _secretView, _sessionGen) { ids, open, secret, gen ->
            LibraryView(ids, open, secret && open, gen)
        }
    }

    /** The view as of this instant (used for synchronous checks, never one frame late). */
    fun currentView(): LibraryView {
        ensureLoaded()
        return LibraryView(_privateIds.value, _unlocked.value, _secretView.value && _unlocked.value, _sessionGen.value)
    }

    /** True while the whole Read mode must stay closed (checked before anything from Read is shown). */
    fun readLocked(): Boolean {
        ensureLoaded()
        return _readLocked.value
    }

    /** Ids to hide right now (all private books while the vault is locked, none while it's open). */
    fun hiddenIds(): Set<Long> {
        ensureLoaded()
        return if (_unlocked.value) emptySet() else _privateIds.value
    }

    /** Emits the ids to hide whenever the private list or the lock changes. */
    val hiddenFlow by lazy {
        ensureLoaded()
        combine(_privateIds, _unlocked) { ids, open -> if (open) emptySet() else ids }
    }

    fun isPrivate(mangaId: Long): Boolean {
        ensureLoaded()
        return mangaId in _privateIds.value
    }

    /** This book must stay closed right now (lists use [hiddenIds], which a pass never changes). */
    fun isHidden(mangaId: Long): Boolean {
        ensureLoaded()
        return BookPassRule.hidden(mangaId, _privateIds.value, _unlocked.value, _pass.value)
    }

    /* ── One private book without opening the Private Library (see [BookPass]) ── */
    private val _pass = MutableStateFlow<BookPass?>(null)
    val pass: StateFlow<BookPass?> = _pass.asStateFlow()

    fun hasPass(mangaId: Long): Boolean = _pass.value?.mangaId == mangaId

    /** Lets this one private book be read. False when it isn't private or Read is locked. */
    fun givePass(mangaId: Long, from: BookPass.From): Boolean {
        ensureLoaded()
        if (!BookPassRule.mayGive(mangaId, _privateIds.value, _readLocked.value)) return false
        _pass.value = BookPass(mangaId, from)
        return true
    }

    /** The book page or the reader that had the pass was closed. */
    fun leavePass(mangaId: Long, from: BookPass.From) {
        _pass.value = BookPassRule.afterLeaving(_pass.value, mangaId, from)
    }

    /** Checks it's you (the same check as [unlock]) and opens nothing. Null on success. */
    suspend fun verify(activity: FragmentActivity, pinVerified: Boolean = false): String? {
        ensureLoaded()
        if (_readLocked.value) return "Unlock Read first."
        val gen = revealGeneration
        val error = when {
            !protectPrivateLibrary.value -> null
            pinVerified -> { markVerified(); null }
            recentlyVerified() -> null
            else -> authenticate(activity, "Verify identity").also { if (it == null) markVerified() }
        }
        if (error != null) return error
        return if (gen != revealGeneration || _readLocked.value) "Not unlocked" else null
    }

    /** Checks it's you, then opens this one book only: the Private Library stays closed. Null on success. */
    suspend fun openOne(activity: FragmentActivity, mangaId: Long, from: BookPass.From): String? =
        verify(activity) ?: if (givePass(mangaId, from)) null else "Not unlocked"

    fun add(ids: Collection<Long>) {
        ensureLoaded()
        val first: Boolean
        synchronized(idsLock) {
            first = _privateIds.value.isEmpty() && ids.isNotEmpty()
            save(_privateIds.value + ids)
        }
        // your first private book: "Lock private books" turns on (unless you already chose a setting)
        if (first && !prefs.contains("protect_private_library")) setProtectPrivateLibrary(true)
    }

    fun remove(ids: Collection<Long>) {
        ensureLoaded()
        synchronized(idsLock) { save(_privateIds.value - ids.toSet()) }
    }

    /**
     * Marks books private and writes the flag to disk before returning (used before a migration
     * or restore makes a book visible). The flag is set in memory first, so the book is hidden
     * even while the write runs. Returns false if the write failed: the caller must then refuse
     * to show the book; the in-memory flag stays on so nothing leaks for the rest of the session.
     */
    fun addNow(ids: Collection<Long>): Boolean {
        ensureLoaded()
        if (ids.isEmpty()) return true
        val first: Boolean
        val ok = synchronized(idsLock) {
            first = _privateIds.value.isEmpty()
            val next = _privateIds.value + ids
            _privateIds.value = next
            runCatching { prefs.edit().putStringSet("private_ids", next.map { it.toString() }.toSet()).commit() }.getOrDefault(false)
        }
        if (ok && first && !prefs.contains("protect_private_library")) setProtectPrivateLibrary(true)
        return ok
    }

    /** Undoes [addNow] after a refused migration (written to disk before returning). */
    fun removeNow(ids: Collection<Long>): Boolean {
        ensureLoaded()
        if (ids.isEmpty()) return true
        return synchronized(idsLock) {
            val next = _privateIds.value - ids.toSet()
            _privateIds.value = next
            runCatching { prefs.edit().putStringSet("private_ids", next.map { it.toString() }.toSet()).commit() }.getOrDefault(false)
        }
    }

    private val idsLock = Any()

    /** The last Make private / Make public from the library selection (for the Undo / View bar). */
    val lastPrivacyChange = MutableStateFlow<PrivacyChange?>(null)

    /** Marks books private (only those that weren't already, so Undo restores exactly them). */
    fun makePrivate(ids: Collection<Long>): PrivacyChange? {
        ensureLoaded()
        val newly = ids.toSet() - _privateIds.value
        if (newly.isEmpty()) return null
        add(newly)
        // Companion: stop any background processing of these books and drop their recognised (OCR) text
        runCatching { eu.kanade.presentation.more.MugiCompanionBackfill.onMadePrivate(newly) }
        return PrivacyChange(newly, madePrivate = true, generation = _sessionGen.value).also { lastPrivacyChange.value = it }
    }

    /** Makes private books public again (same book, chapters, progress, downloads and tracking). */
    fun makePublic(ids: Collection<Long>): PrivacyChange? {
        ensureLoaded()
        val newly = ids.toSet().intersect(_privateIds.value)
        if (newly.isEmpty()) return null
        remove(newly)
        return PrivacyChange(newly, madePrivate = false, generation = _sessionGen.value).also { lastPrivacyChange.value = it }
    }

    /** Puts the privacy flag back exactly as it was before [change]. */
    fun undo(change: PrivacyChange) {
        ensureLoaded()
        if (change.madePrivate) remove(change.ids) else add(change.ids)
        if (lastPrivacyChange.value?.id == change.id) lastPrivacyChange.value = null
    }

    private fun save(ids: Set<Long>) {
        _privateIds.value = ids
        // written to disk before returning: a profile switch right after (the app restarts) must not lose it
        prefs.edit().putStringSet("private_ids", ids.map { it.toString() }.toSet()).commit()
    }

    fun setLockEntireRead(on: Boolean) {
        setKeepClosed(KeepClosed.from(locked = on, cover = false))
    }

    fun setProtectPrivateLibrary(on: Boolean) {
        protectPrivateLibrary.value = on
        prefs.edit().putBoolean("protect_private_library", on).apply()
        if (on) { _vaultGrant.value = false; _pass.value = null; verifiedAt = 0L }
        refresh()
    }
    fun setLockTimeout(seconds: Int) {
        lockTimeout.value = seconds
        lockOnBackground.value = seconds != -1
        prefs.edit().putInt("lock_timeout", seconds).putBoolean("lock_on_background", seconds != -1).apply()
    }
    fun setVaultTimeout(seconds: Int) {
        vaultTimeout.value = seconds
        prefs.edit().putInt("vault_timeout", seconds).apply()
    }
    fun setSwitchWaits(on: Boolean) { switchWaits.value = on; prefs.edit().putBoolean("switch_waits", on).apply() }
    fun setLockWhileReading(on: Boolean) { lockWhileReading.value = on; prefs.edit().putBoolean("lock_while_reading", on).apply() }
    fun setLockOnBackground(on: Boolean) { lockOnBackground.value = on; prefs.edit().putBoolean("lock_on_background", on).apply() }
    fun setHideNotifications(on: Boolean) { hideNotifications.value = on; prefs.edit().putBoolean("hide_notifications", on).apply() }

    fun setCollectorBooks(on: Boolean) { collectorBooks.value = on; prefs.edit().putBoolean("collector_books", on).apply() }

    /** Locks Captain's Vault only (Read stays open). Every lock also ends the "recently verified" window. */
    fun lock() {
        verifiedAt = 0L
        revealGeneration++
        _pass.value = null
        _vaultGrant.value = false
        refresh()
    }

    /** Locks Captain's Quarters, and with it Captain's Vault. */
    fun lockRead() {
        verifiedAt = 0L
        revealGeneration++
        _pass.value = null
        _quartersGrant.value = false
        _vaultGrant.value = false
        refresh()
    }

    /*
     * One rule for every way of leaving (screen off, another app, Cinema): note when you left, lock
     * at once only for "Immediately", and on return lock each level whose own timer ran out.
     * "Manually only" never locks by itself. Leaving again while away keeps the first time (the
     * timer is never restarted). Each level (Library, Secret Library) uses its own timer.
     */
    @Volatile private var awayAt = 0L
    /** True while the Library (Read) side is the one in front (the reader counts as Read). */
    @Volatile private var inRead = false

    private fun markAway() {
        if (awayAt == 0L) awayAt = now()
        if (lockTimeout.value == 0) lockRead()
        if (vaultTimeout.value == 0) lock()
    }

    private fun checkReturn() {
        val at = awayAt
        awayAt = 0L
        if (at == 0L) return
        val away = now() - at
        val t = lockTimeout.value
        if (t >= 0 && away >= t * 1000L) lockRead()
        val v = vaultTimeout.value
        if (v >= 0 && away >= v * 1000L) lock()
    }

    /** Leaving the Library for Cinema (Watch / Ani-Drama). */
    fun leaveRead() {
        ensureLoaded()
        inRead = false
        markAway()
    }

    /** The Library is in front again (after Cinema, another app or the screen): apply the timers. */
    fun onReadEntered() {
        ensureLoaded()
        inRead = true
        checkReturn()
    }

    /** The whole app went to the background (another app, home screen). */
    fun onAppBackground() {
        ensureLoaded()
        // in Cinema the Library is already "away" since the switch; keep that time
        markAway()
        coverAway()
    }

    /** MugiVerse is back: only the Library side applies the timers now (Cinema does on entering). */
    fun onAppForeground() {
        ensureLoaded()
        coverReturn()
        if (inRead) checkReturn()
    }

    /** The phone's screen turned off: the same timers (no separate rule). */
    fun onScreenOff() {
        ensureLoaded()
        markAway()
    }

    /** Whether notifications should leave out titles because Read itself is locked. */
    fun hideReadInNotifications(): Boolean {
        ensureLoaded()
        return KeepClosed.hidesNames(keepClosed.value) && hideNotifications.value
    }

    @Volatile private var authenticating = false

    /**
     * Shows the phone's own fingerprint / PIN / pattern prompt. No screen lock set up means no
     * unlock (it never lets you through without one). Returns null on success, else a message.
     */
    suspend fun authenticate(activity: FragmentActivity, title: String = "Unlock Private Library"): String? {
        if (!activity.isAuthenticationSupported()) {
            return "Set up a screen lock (fingerprint, PIN or pattern) in your phone's settings first."
        }
        if (authenticating) return "Already asking"
        authenticating = true
        return try {
            suspendCancellableCoroutine { cont ->
                activity.startAuthentication(
                    title,
                    "Confirm it's you",
                    callback = object : AuthenticatorUtil.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(
                            activity: FragmentActivity?,
                            result: androidx.biometric.BiometricPrompt.AuthenticationResult,
                        ) {
                            super.onAuthenticationSucceeded(activity, result)
                            if (cont.isActive) cont.resume(null)
                        }

                        override fun onAuthenticationError(
                            activity: FragmentActivity?,
                            errorCode: Int,
                            errString: CharSequence,
                        ) {
                            super.onAuthenticationError(activity, errorCode, errString)
                            if (cont.isActive) cont.resume(errString.toString().ifBlank { "Not unlocked" })
                        }
                    },
                )
            }
        } finally {
            authenticating = false
        }
    }

    /** For the Watch side, which only knows it has an Activity. */
    suspend fun authenticateFrom(activity: android.app.Activity, title: String): String? {
        val fa = activity as? FragmentActivity ?: return "Unlocking isn't available on this screen."
        return authenticate(fa, title)
    }

    /** Level 2: unlocks Captain's Vault only (never the Quarters). */
    suspend fun unlock(activity: FragmentActivity, pinVerified: Boolean = false): String? {
        ensureLoaded()
        if (_readLocked.value) return "Unlock Read first."
        val gen = revealGeneration
        // not protected: revealing needs no check (the existing setting decides, unchanged).
        // Protected: a PIN just typed in the hologram, a check in the last few minutes (no second
        // prompt), or the phone's own prompt.
        val error = when {
            !protectPrivateLibrary.value -> null
            pinVerified -> { markVerified(); null }
            recentlyVerified() -> null
            // only a check made for private books starts the "no second prompt" window
            // (unlocking Read never counts: "Lock private books" means a separate check)
            else -> authenticate(activity, "Verify identity").also { if (it == null) markVerified() }
        }
        if (error == null) {
            // a lock (or profile change, which restarts the app) since asking cancels this result
            if (gen != revealGeneration || _readLocked.value) return "Not unlocked"
            _vaultGrant.value = true
            refresh()
        }
        return error
    }

    /** Level 1: unlocks Captain's Quarters only (the Private Library stays locked). */
    /**
     * Unlocks Read. [pinVerified] = the app PIN was just checked (Verify with: App PIN), so the
     * phone's prompt isn't shown again. Unlocking Read never reveals private books.
     */
    suspend fun unlockRead(activity: FragmentActivity, pinVerified: Boolean = false): String? {
        ensureLoaded()
        val error = if (pinVerified && hasAppPin()) null else authenticate(activity, "Unlock Read")
        if (error == null) {
            _quartersGrant.value = true
            refresh()
        }
        return error
    }
}

/** When the Library's cover closes again. */
object LibraryCoverRule {
    const val AWAY_MS = 60_000L

    /** After more than a minute away from MugiVerse; never in the middle of a chapter. */
    fun closes(leftAt: Long, now: Long, reading: Boolean): Boolean = leftAt != 0L && now - leftAt > AWAY_MS && !reading
}

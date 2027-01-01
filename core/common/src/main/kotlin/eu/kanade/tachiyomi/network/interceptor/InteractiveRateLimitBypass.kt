package eu.kanade.tachiyomi.network.interceptor

/**
 * Lets an interactive, user-initiated fetch (e.g. opening a novel that's never been loaded, or
 * tapping refresh) skip [PerHostDynamicRateLimitInterceptor]'s pacing for the duration of that
 * one fetch, while background jobs (library update, mass import, chapter downloads) stay fully
 * throttled. Without this, a foreground screen the user is actively staring at can block for the
 * same multi-second-per-request pacing that's appropriate for a large unattended batch job.
 *
 * Keyed by host rather than thread/coroutine context on purpose: OkHttp dispatches calls (and
 * therefore runs interceptors) on its own Dispatcher executor threads, not the calling
 * coroutine's thread, so a ThreadLocal or CoroutineContext element set by the caller would never
 * be visible inside intercept(). A host-keyed refcount works regardless of which thread actually
 * ends up executing the request.
 */
object InteractiveRateLimitBypass {
    private val refCounter = HostRefCounter()

    /** Also for another address of the same site (api.example.com while example.com is being looked at). */
    fun isBypassed(host: String): Boolean = refCounter.isActive(host) || refCounter.isSiteActive(host)

    private val here = ThreadLocal<Boolean>()

    /**
     * For a request made and answered on this very thread, whatever its host: a novel plugin often asks another address of
     * its site (api.example.com) than the one that is bypassed, and then somebody looking at the screen waited in line.
     */
    fun <T> onThisThread(on: Boolean, block: () -> T): T {
        if (!on) return block()
        val before = here.get()
        here.set(true)
        try {
            return block()
        } finally {
            if (before == null) here.remove() else here.set(before)
        }
    }

    internal fun isOnThisThread(): Boolean = here.get() == true

    suspend fun <T> bypassing(host: String?, block: suspend () -> T): T = refCounter.track(host, block)

    /** Non-suspend twin of [bypassing], for use from [RateLimitExemptInterceptor]. */
    fun <T> bypassingBlocking(host: String?, block: () -> T): T = refCounter.trackBlocking(host, block)
}

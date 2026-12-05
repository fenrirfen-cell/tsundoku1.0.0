package app.cash.quickjs

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.Closeable
import com.dokar.quickjs.QuickJs as DokarQuickJs

class QuickJs private constructor(private val delegate: DokarQuickJs) : Closeable {

    fun evaluate(script: String): Any? = jsErrors {
        runBlocking(Dispatchers.Default) { delegate.evaluate<Any?>(script) }
    }

    fun evaluate(script: String, fileName: String): Any? = jsErrors {
        runBlocking(Dispatchers.Default) { delegate.evaluate<Any?>(script, fileName) }
    }

    fun compile(sourceCode: String, fileName: String): ByteArray = jsErrors { delegate.compile(sourceCode, fileName) }

    fun execute(bytecode: ByteArray): Any? = jsErrors {
        runBlocking(Dispatchers.Default) { delegate.evaluate<Any?>(bytecode) }
    }

    /**
     * Script errors come out as [QuickJsException], like the original library, so an extension's
     * own `catch (e: QuickJsException)` works (instead of the whole library update failing).
     */
    private inline fun <T> jsErrors(block: () -> T): T = try {
        block()
    } catch (e: QuickJsException) {
        throw e
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Error) {
        throw e
    } catch (e: Exception) {
        throw QuickJsException(e.message ?: e.toString()).also { it.initCause(e) }
    }

    override fun close() = delegate.close()

    private fun addTimerShims() {
        runCatching { evaluate(TIMER_SHIMS) }
        runCatching { evaluate(BROWSER_SHIMS) }
    }

    companion object {
        @JvmStatic
        fun create(): QuickJs = QuickJs(DokarQuickJs.create(Dispatchers.Default)).also { it.addTimerShims() }

        /**
         * Some extensions run a site's script that calls setInterval (often an anti-debugging
         * loop), which this engine doesn't have ("setInterval is not defined"). It's provided as
         * a harmless stand-in that never fires, so a script can't keep the engine busy forever.
         */
        private const val TIMER_SHIMS = """
            (function () {
                var g = typeof globalThis !== 'undefined' ? globalThis : this;
                var seq = 1;
                if (typeof g.setInterval === 'undefined') g.setInterval = function () { return seq++; };
                if (typeof g.clearInterval === 'undefined') g.clearInterval = function () {};
                if (typeof g.clearTimeout === 'undefined') g.clearTimeout = function () {};
            })();
        """

        /**
         * Some extensions run a site's own browser script (e.g. Comix's main.js), which reads
         * `window` / `self` and fails with "ReferenceError: window is not defined" here. These
         * stand-ins point window / self at the engine's global object and add a plain navigator,
         * location and no-op event listeners, each ONLY if it doesn't exist yet. There is still no
         * `document`, so scripts that check for a real page keep their non-browser path.
         */
        const val BROWSER_SHIMS = """
            (function () {
                var g = typeof globalThis !== 'undefined' ? globalThis : this;
                if (typeof g.window === 'undefined') g.window = g;
                if (typeof g.self === 'undefined') g.self = g;
                if (typeof g.top === 'undefined') g.top = g;
                if (typeof g.parent === 'undefined') g.parent = g;
                var noop = function () {};
                if (typeof g.addEventListener === 'undefined') g.addEventListener = noop;
                if (typeof g.removeEventListener === 'undefined') g.removeEventListener = noop;
                if (typeof g.dispatchEvent === 'undefined') g.dispatchEvent = function () { return true; };
                if (typeof g.navigator === 'undefined') g.navigator = {
                    userAgent: 'Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36',
                    language: 'en-US', languages: ['en-US', 'en'], platform: 'Linux armv8l',
                    cookieEnabled: true, onLine: true, webdriver: false, hardwareConcurrency: 8
                };
                if (typeof g.location === 'undefined') g.location = {
                    href: 'about:blank', origin: 'null', protocol: 'https:', host: '', hostname: '',
                    port: '', pathname: '/', search: '', hash: '',
                    toString: function () { return this.href; }
                };
            })();
        """
    }
}

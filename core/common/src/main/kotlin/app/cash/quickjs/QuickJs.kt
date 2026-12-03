package app.cash.quickjs

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.Closeable
import com.dokar.quickjs.QuickJs as DokarQuickJs

class QuickJs private constructor(private val delegate: DokarQuickJs) : Closeable {

    fun evaluate(script: String): Any? = runBlocking(Dispatchers.Default) {
        delegate.evaluate<Any?>(script)
    }

    fun evaluate(script: String, fileName: String): Any? = runBlocking(Dispatchers.Default) {
        delegate.evaluate<Any?>(script, fileName)
    }

    fun compile(sourceCode: String, fileName: String): ByteArray = delegate.compile(sourceCode, fileName)

    fun execute(bytecode: ByteArray): Any? = runBlocking(Dispatchers.Default) {
        delegate.evaluate<Any?>(bytecode)
    }

    override fun close() = delegate.close()

    private fun addTimerShims() {
        runCatching { evaluate(TIMER_SHIMS) }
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
    }
}

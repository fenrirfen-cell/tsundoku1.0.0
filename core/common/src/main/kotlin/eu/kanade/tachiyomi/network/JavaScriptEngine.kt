package eu.kanade.tachiyomi.network

import android.content.Context
import com.dokar.quickjs.quickJs
import tachiyomi.core.common.util.lang.withIOContext

/**
 * Util for evaluating JavaScript in sources.
 */
@Suppress("UNUSED", "UNCHECKED_CAST")
class JavaScriptEngine(context: Context) {

    /**
     * Evaluate arbitrary JavaScript code and get the result as a primtive type
     * (e.g., String, Int).
     *
     * @since extensions-lib 1.4
     * @param script JavaScript to execute.
     * @return Result of JavaScript code as a primitive type.
     */
    suspend fun <T> evaluate(script: String): T = withIOContext {
        quickJs {
            // same harmless timer stand-ins as app.cash.quickjs.QuickJs (setInterval is missing)
            runCatching {
                evaluate<Any?>(
                    "(function(){var g=globalThis,s=1;" +
                        "if(typeof g.setInterval==='undefined')g.setInterval=function(){return s++};" +
                        "if(typeof g.clearInterval==='undefined')g.clearInterval=function(){};" +
                        "if(typeof g.clearTimeout==='undefined')g.clearTimeout=function(){};})();",
                )
            }
            // window / self / navigator stand-ins for sites' browser scripts (same as app.cash.quickjs.QuickJs)
            runCatching { evaluate<Any?>(app.cash.quickjs.QuickJs.BROWSER_SHIMS) }
            evaluate<Any?>(script) as T
        }
    }
}

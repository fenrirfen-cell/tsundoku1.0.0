package eu.kanade.presentation.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** How clear the island's glass is, from dark to crystal clear and anything in between (owner, Dec 29). Kept on this phone. */
object MugiIslandGlass {
    class Step(val name: String, val line: String, val at: Float, val blur: Float, val tint: Float)

    val Steps = listOf(
        Step("Dark", "Like it was before", 0f, 22f, 0.90f),
        Step("Smoky", "Dark, with a little color coming through", 0.2f, 15f, 0.64f),
        Step("Frosted", "Soft colors, no shapes", 0.4f, 9f, 0.42f),
        Step("Soft", "You can make out the covers", 0.6f, 4f, 0.27f),
        Step("Clear", "You see what's behind it, just a touch soft", CLEAR, 1.5f, 0.17f),
        Step("Crystal clear", "Nothing in between. Words are harder to read", 1f, 0.5f, 0.06f),
    )
    private const val CLEAR = 0.8f
    private const val KEY = "glass"

    private fun prefs() = runCatching { Injekt.get<android.app.Application>().getSharedPreferences("mugi_read_bar", android.content.Context.MODE_PRIVATE) }.getOrNull()

    var value by mutableStateOf(prefs()?.getFloat(KEY, CLEAR) ?: CLEAR)
        private set

    fun set(v: Float) { value = v.coerceIn(0f, 1f) }
    fun save() { prefs()?.edit()?.putFloat(KEY, value)?.apply() }

    /** The very start of the slider is the old dark bar, drawn like it always was. */
    val dark: Boolean get() = value < 0.02f

    fun step(v: Float): Step = Steps.minBy { kotlin.math.abs(it.at - v) }

    /** Blur (in dp) and how dark the tint is at [v]; between two steps it's in between (tested). */
    fun look(v: Float): Pair<Float, Float> {
        val b = Steps.firstOrNull { it.at >= v } ?: Steps.last()
        val a = Steps.lastOrNull { it.at <= v } ?: Steps.first()
        if (a === b) return a.blur to a.tint
        val t = (v - a.at) / (b.at - a.at)
        return a.blur + (b.blur - a.blur) * t to a.tint + (b.tint - a.tint) * t
    }

    val blur: Dp get() = look(value).first.dp
    val tint: Float get() = look(value).second
}

package eu.kanade.presentation.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.manga.model.MangaCover

/** A page's colors, taken from one hue: always dark behind, light on top, so text reads the same on every cover. */
class MugiTint(hue: Float, saturation: Float) {
    private val s = saturation.coerceIn(0.35f, 0.75f)
    val bg = Color.hsv(hue, s * 0.75f, 0.11f)
    val card = Color.hsv(hue, s * 0.65f, 0.18f)
    val border = Color.hsv(hue, s * 0.5f, 0.29f)
    val glow = Color.hsv(hue, s, 0.85f)
    val accent = Color.hsv(hue, 0.42f, 1f)
    val onAccent = Color.hsv(hue, 0.8f, 0.17f)
    val bookCard = Color.hsv(hue, s * 0.85f, 0.38f)
    val bookCardEnd = Color.hsv(hue, s * 0.8f, 0.24f)
}

/** Colors from covers (owner, Dec 27). A black, white or gray cover has none: the page stays navy. */
object MugiCoverTint {
    private val known = java.util.concurrent.ConcurrentHashMap<String, Result<MugiTint?>>()

    private fun key(cover: MangaCover) = "${cover.mangaId}|${cover.url}|${cover.lastModified}"

    /** Looked at already, also when it turned out to have no color. */
    fun knows(cover: MangaCover) = known.containsKey(key(cover))

    fun cached(cover: MangaCover): MugiTint? = known[key(cover)]?.getOrNull()

    suspend fun of(context: Context, cover: MangaCover): MugiTint? {
        known[key(cover)]?.let { return it.getOrNull() }
        return withContext(Dispatchers.IO) {
            try {
                val image = context.imageLoader.execute(
                    ImageRequest.Builder(context).data(cover).size(48).allowHardware(false).build(),
                ).image ?: return@withContext null
                val bitmap = image.toBitmap()
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val tint = pick(pixels)?.let { (h, s) -> MugiTint(h, s) }
                if (known.size > 600) known.clear()
                known[key(cover)] = Result.success(tint)
                tint
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }

    /** Pure (unit-tested): the cover's main hue and how strong it is, or null when it has hardly any color. */
    internal fun pick(pixels: IntArray): Pair<Float, Float>? {
        if (pixels.isEmpty()) return null
        val weight = FloatArray(24)
        val sat = FloatArray(24)
        val x = FloatArray(24)
        val y = FloatArray(24)
        var total = 0f
        for (p in pixels) {
            val r = (p shr 16 and 0xFF) / 255f
            val g = (p shr 8 and 0xFF) / 255f
            val b = (p and 0xFF) / 255f
            val max = maxOf(r, g, b)
            val d = max - minOf(r, g, b)
            if (max < 0.18f || d / max < 0.22f) continue
            val h = 60f * when (max) {
                r -> ((g - b) / d + 6f) % 6f
                g -> (b - r) / d + 2f
                else -> (r - g) / d + 4f
            }
            val w = d * max.coerceAtLeast(0.4f)
            val bin = (h / 15f).toInt().coerceIn(0, 23)
            val a = Math.toRadians(h.toDouble())
            weight[bin] += w
            sat[bin] += d / max * w
            x[bin] += (Math.cos(a) * w).toFloat()
            y[bin] += (Math.sin(a) * w).toFloat()
            total += w
        }
        if (total / pixels.size < 0.03f) return null
        // a hue sits across neighbours, so they're counted together
        fun sum(a: FloatArray, i: Int) = a[(i + 23) % 24] + a[i] + a[(i + 1) % 24]
        val best = weight.indices.maxBy { sum(weight, it) }
        val hue = (Math.toDegrees(Math.atan2(sum(y, best).toDouble(), sum(x, best).toDouble())).toFloat() + 360f) % 360f
        return hue to sum(sat, best) / sum(weight, best)
    }
}

@Composable
fun rememberCoverTint(cover: MangaCover, enabled: Boolean = true): MugiTint? {
    val context = LocalContext.current.applicationContext
    val tint by produceState(if (enabled) MugiCoverTint.cached(cover) else null, cover.mangaId, cover.url, cover.lastModified, enabled) {
        value = if (enabled) MugiCoverTint.of(context, cover) else null
        // the picture didn't come (a busy site): the card would stay gray although the cover shows up a moment later
        for (wait in listOf(2_000L, 5_000L, 12_000L)) {
            if (!enabled || MugiCoverTint.knows(cover)) break
            kotlinx.coroutines.delay(wait)
            value = MugiCoverTint.of(context, cover)
        }
    }
    return tint
}

package eu.kanade.presentation.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.manga.model.MangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.max

/** What is behind the glass (owner-approved Dec 30). The page is the same with all of them. */
enum class MugiLook(val title: String, val light: Boolean) {
    BOOK("My book", false),
    PICTURE("My picture", false),
    COLOR("One color", false),
    PAPER("Paper", true),
    MIST("Mist", true),
    SAKURA("Sakura", true),
    SUNSET("Sunset", true),
}

/** On inside pages that are drawn in the glass look, for parts that other pages share. */
val LocalMugiGlass = staticCompositionLocalOf { false }

/** The glass look of the regular reading side: its colors, and which look is on. The Private Library keeps its own. */
object MugiGlass {
    private const val KEY = "look"

    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences("mugi_read_bar", Context.MODE_PRIVATE)
    }.getOrNull()

    var look by mutableStateOf(MugiLook.entries.firstOrNull { it.name == prefs()?.getString(KEY, null) } ?: MugiLook.BOOK)
        private set

    fun use(next: MugiLook) {
        look = next
        prefs()?.edit()?.putString(KEY, next.name)?.apply()
    }

    /** How light each look is (owner, Jan 2): 0 = lightest, 1 = darkest. The light ones start at 0, the dark ones in the middle: as they were. */
    private val shades = androidx.compose.runtime.mutableStateMapOf<MugiLook, Float>().apply {
        MugiLook.entries.forEach { l -> prefs()?.let { p -> if (p.contains("shade_${l.name}")) put(l, p.getFloat("shade_${l.name}", 0f).coerceIn(0f, 1f)) } }
    }

    fun shade(l: MugiLook = look): Float = shades[l] ?: if (l.light) 0f else 0.5f

    fun shade(l: MugiLook, to: Float, keep: Boolean) {
        shades[l] = to.coerceIn(0f, 1f)
        if (keep) prefs()?.edit()?.putFloat("shade_${l.name}", to.coerceIn(0f, 1f))?.apply()
    }

    /** What a light look goes toward when it gets darker. */
    internal fun deep(l: MugiLook): Color = when (l) {
        MugiLook.PAPER -> Color(0xFFB98F63)
        MugiLook.MIST -> Color(0xFF7F93AD)
        MugiLook.SAKURA -> Color(0xFFC96E94)
        else -> Color(0xFFB9604E)
    }
    internal const val DEEP = 0.42f

    private fun toned(c: Color): Color = androidx.compose.ui.graphics.lerp(c, deep(look), DEEP * shade())

    /** Change this page is open: the island stays out of the way. */
    var editing by mutableStateOf(false)

    /** A page in the glass look is showing: the bottom bar goes along with it. */
    var page by mutableStateOf(false)

    /** Home, a source's page or AniList's is open and drawn in glass. */
    var plugin by mutableStateOf(false)

    /** Pages over Home that are in glass too (a row's whole list, Search). */
    var over by androidx.compose.runtime.mutableIntStateOf(0)

    /** Open pages of Settings: there the shared colors ([MugiIslandLook], [MugiScreenColors]) go along with the look too. */
    internal val inside = mutableIntStateOf(0)
    val settings: Boolean get() = inside.intValue > 0

    val light: Boolean get() = look.light && (page || over > 0 || settings)

    val ink: Color get() = if (light) inkOf(look) else Color(0xFFF5F5F7)

    internal fun inkOf(look: MugiLook): Color = when {
        !look.light -> Color(0xFFF5F5F7)
        look == MugiLook.PAPER -> Color(0xFF33281B)
        look == MugiLook.MIST -> Color(0xFF1E2530)
        look == MugiLook.SAKURA -> Color(0xFF3A1A2A)
        else -> Color(0xFF3B1F14)
    }

    /** Smaller words and the numbers beside names. */
    val soft: Color get() = if (light) androidx.compose.ui.graphics.lerp(softOf(), ink, 0.55f * shade()) else softOf()

    private fun softOf(): Color = when {
        !light -> Color(0xFFC9C6D0)
        look == MugiLook.PAPER -> Color(0xFF6F5F4B)
        look == MugiLook.MIST -> Color(0xFF4F5968)
        look == MugiLook.SAKURA -> Color(0xFF80546A)
        else -> Color(0xFF7A5340)
    }

    /** The one main button, and the word on it. */
    val main: Color get() = if (light) ink else Color(0xFFF5F6F8)
    val onMain: Color get() = if (light) Color(0xFFFFFBF6) else Color(0xFF141416)

    val progress: Color get() = when {
        !light -> Color(0xFFFF5C61)
        look == MugiLook.PAPER -> Color(0xFFB5452F)
        look == MugiLook.MIST -> Color(0xFFB8323F)
        look == MugiLook.SAKURA -> Color(0xFFC9356A)
        else -> Color(0xFFC04420)
    }
    val track: Color get() = if (light) ink.copy(alpha = 0.17f) else Color(0x3DFFFFFF)
    val line: Color get() = if (light) ink.copy(alpha = 0.16f) else Color(0x26FFFFFF)

    /** New chapters on a cover. */
    val New = Color(0xFFFFA94D)
    val OnNew = Color(0xFF121214)

    /** The page before its picture is there, and what its bottom fades to. */
    val base: Color get() = if (light) toned(baseOf()) else baseOf()

    private fun baseOf(): Color = when {
        !light -> Color(0xFF0A0A0A)
        look == MugiLook.PAPER -> Color(0xFFE4D7BE)
        look == MugiLook.MIST -> Color(0xFFC4CCD7)
        look == MugiLook.SAKURA -> Color(0xFFF6D8E3)
        else -> Color(0xFFF1AF9C)
    }

    internal val petals = listOf(
        0.08f to 0.10f, 0.33f to 0.05f, 0.71f to 0.03f, 0.93f to 0.12f, 0.56f to 0.15f, 0.02f to 0.27f, 0.97f to 0.31f, 0.42f to 0.40f,
        0.88f to 0.45f, 0.03f to 0.52f, 0.60f to 0.55f, 0.98f to 0.63f, 0.22f to 0.66f, 0.02f to 0.76f, 0.78f to 0.79f, 0.44f to 0.88f, 0.95f to 0.92f,
    )
}

private fun Brush.Companion.slanted(size: Size, vararg stops: Pair<Float, Color>): Brush {
    // CSS linear-gradient(165deg): almost straight down, a little to the right
    val dx = 0.2588f
    val dy = 0.9659f
    val half = (size.width * dx + size.height * dy) / 2f
    val c = Offset(size.width / 2, size.height / 2)
    return linearGradient(*stops, start = Offset(c.x - dx * half, c.y - dy * half), end = Offset(c.x + dx * half, c.y + dy * half))
}

/** The glass on any shape. What's behind the page is already blurred, so the glass itself is only light and an edge. */
internal fun DrawScope.drawMugiGlass(shape: Shape, on: Boolean = false, tint: Boolean = true) {
    if (size.width <= 0f || size.height <= 0f) return
    val outline = shape.createOutline(size, layoutDirection, this)
    val light = MugiGlass.light
    if (on) {
        // one raised piece of clear glass: soft shadow under it, no red line and no strip on top (owner-approved, Jan 2)
        val dark = if (light) Color(0xFF5A401A) else Color.Black
        translate(0f, 1.5.dp.toPx()) {
            listOf(2.5f to 0.10f, 5.5f to 0.06f, 9f to 0.035f).forEach { (w, a) -> drawOutline(outline, dark.copy(alpha = if (light) a else a * 1.6f), style = Stroke(w.dp.toPx())) }
        }
        if (light) drawOutline(outline, Brush.verticalGradient(0f to Color.White, 0.55f to Color(0xF2FFFFFF), 1f to Color(0xCCFFFFFF)))
        else drawOutline(outline, Brush.verticalGradient(0f to Color(0x5CFFFFFF), 0.55f to Color(0x3DFFFFFF), 1f to Color(0x29FFFFFF)))
    } else {
        if (tint && !light) drawOutline(outline, Color(0x420E0E10))
        drawOutline(
            outline,
            if (light) Brush.slanted(size, 0f to Color(0xB8FFFFFF), 0.48f to Color(0x57FFFFFF), 1f to Color(0x85FFFFFF))
            else Brush.slanted(size, 0f to Color(0x38FFFFFF), 0.48f to Color(0x0DFFFFFF), 1f to Color(0x1FFFFFFF)),
        )
    }
    val w = (if (on) 1.25.dp else 1.dp).toPx()
    val inner = Size(size.width - w, size.height - w)
    val rim = shape.createOutline(inner, layoutDirection, this)
    val top = if (light) Color.White else Color(0x80FFFFFF)
    val side = if (on && light) Color.White else if (on) Color(0x66FFFFFF) else if (light) Color(0xBFFFFFFF) else Color(0x2EFFFFFF)
    val reach = (22.dp.toPx() / size.height).coerceIn(0.02f, 0.6f)
    translate(w / 2, w / 2) {
        drawOutline(rim, if (on && light) Brush.verticalGradient(listOf(side, side)) else Brush.verticalGradient(0f to top, reach to side, 1f to side), style = Stroke(w))
    }
}

internal fun Modifier.mugiGlass(shape: Shape, on: Boolean = false, tint: Boolean = true): Modifier = drawBehind { drawMugiGlass(shape, on, tint) }.clip(shape)

/** The quieter glass of buttons that lie on glass already (menus). */
internal fun Modifier.mugiGlassKey(shape: Shape, on: Boolean = false): Modifier = if (on) mugiGlass(shape, on = true) else drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    onDrawBehind {
        drawOutline(outline, if (MugiGlass.light) Brush.verticalGradient(listOf(Color(0x99FFFFFF), Color(0x5CFFFFFF))) else Brush.verticalGradient(listOf(Color(0x21FFFFFF), Color(0x0CFFFFFF))))
        drawOutline(outline, if (MugiGlass.light) Color(0xB3FFFFFF) else Color(0x2BFFFFFF), style = Stroke(1.dp.toPx()))
    }
}.clip(shape)

/** The book (or picture) whose colors the page takes. */
object MugiBackdrop {
    /** The book in front on Continue Reading. */
    val cover = mutableStateOf<MangaCover?>(null)

    /** A page with books of its own (a source, AniList) takes their colors. */
    val page = mutableStateOf<MangaCover?>(null)

    /** The book the dial is on; it goes first. */
    val dial = mutableStateOf<MangaCover?>(null)

    /** What the page shows right now, for sheets that lie over it. */
    internal val shown = mutableStateOf<ImageBitmap?>(null)

    private val known = object : LinkedHashMap<String, ImageBitmap>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 24
    }

    fun key(c: MangaCover) = "${c.mangaId}|${c.url}|${c.lastModified}"

    internal fun cached(c: MangaCover?): ImageBitmap? = c?.let { synchronized(known) { known[key(it)] } }

    /** The cover small, blurred and darkened once; drawing it big costs nothing on any phone. */
    internal suspend fun of(context: Context, c: MangaCover): ImageBitmap? {
        cached(c)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val image = context.imageLoader.execute(ImageRequest.Builder(context).data(c).size(96).allowHardware(false).build()).image ?: return@withContext null
                blurred(image.toBitmap()).also { b -> synchronized(known) { known[key(c)] = b } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun blurred(from: Bitmap): ImageBitmap {
        val w = 40
        val h = 60
        val small = Bitmap.createScaledBitmap(from, w, h, true)
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        val out = MugiBlur.soften(px, w, h, 3, 1.35f, 0.62f)
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    private fun file(context: Context) = java.io.File(context.filesDir, "mugi_backdrop.jpg")

    /** Goes up when you pick another picture. */
    internal val pictures = mutableIntStateOf(0)
    internal var mine: ImageBitmap? = null
        private set

    internal fun hasPicture(context: Context) = file(context).exists()

    /** The photo upright, its long side at most 1600. */
    private fun read(context: Context, from: android.net.Uri): Bitmap? {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            return android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(context.contentResolver, from)) { d, info, _ ->
                d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                val less = 1600f / max(info.size.width, info.size.height)
                if (less < 1f) d.setTargetSize((info.size.width * less).toInt().coerceAtLeast(1), (info.size.height * less).toInt().coerceAtLeast(1))
            }
        }
        fun <T> open(use: (java.io.InputStream) -> T): T? = context.contentResolver.openInputStream(from)?.use(use)
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open { BitmapFactory.decodeStream(it, null, size) }
        var step = 1
        while (max(size.outWidth, size.outHeight) / (step * 2) >= 1600) step *= 2
        val b = open { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = step }) } ?: return null
        val turn = when (open { android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) }) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f }
        return if (turn == 0f) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, android.graphics.Matrix().apply { postRotate(turn) }, true)
    }

    /** Keeps a copy of the photo you picked, upright and no bigger than a screen needs. False: it can't be read. */
    internal suspend fun usePicture(context: Context, from: android.net.Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val photo = checkNotNull(read(context, from))
            // written beside the old one first, so a photo that fails never costs you the one you had
            val next = java.io.File(context.filesDir, "mugi_backdrop.tmp")
            next.outputStream().use { check(photo.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
            check(next.renameTo(file(context)))
            mine = null
            withContext(Dispatchers.Main) { pictures.intValue++ }
            true
        }.getOrElse { if (it is CancellationException) throw it else false }
    }

    /** Your own picture, a little soft and dark so words stay clear on it. */
    internal suspend fun picture(context: Context): ImageBitmap? = mine ?: withContext(Dispatchers.IO) {
        runCatching {
            val path = file(context).path
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(path, it) }
            val b = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = (minOf(size.outWidth, size.outHeight) / 480).coerceAtLeast(1) }) ?: return@runCatching null
            val scale = 360f / minOf(b.width, b.height)
            val s = Bitmap.createScaledBitmap(b, (b.width * scale).toInt(), (b.height * scale).toInt(), true)
            val px = IntArray(s.width * s.height)
            s.getPixels(px, 0, s.width, 0, 0, s.width, s.height)
            Bitmap.createBitmap(MugiBlur.soften(px, s.width, s.height, 2, 1.1f, 0.62f), s.width, s.height, Bitmap.Config.ARGB_8888).asImageBitmap().also { mine = it }
        }.getOrNull()
    }
}

/** Pure (tested): three box blurs, which look like one soft blur, then stronger colors and less light. */
internal object MugiBlur {
    fun soften(src: IntArray, w: Int, h: Int, radius: Int, saturation: Float, brightness: Float): IntArray {
        var a = src.copyOf()
        var b = IntArray(src.size)
        repeat(3) {
            pass(a, b, w, h, radius, 1, w)
            pass(b, a, h, w, radius, w, 1)
        }
        b = IntArray(a.size) { i ->
            val r = (a[i] shr 16 and 0xFF).toFloat()
            val g = (a[i] shr 8 and 0xFF).toFloat()
            val bl = (a[i] and 0xFF).toFloat()
            val gray = 0.2126f * r + 0.7152f * g + 0.0722f * bl
            fun c(v: Float) = ((gray + (v - gray) * saturation) * brightness).toInt().coerceIn(0, 255)
            0xFF000000.toInt() or (c(r) shl 16) or (c(g) shl 8) or c(bl)
        }
        a = b
        return a
    }

    /** Averages along one direction; the edge repeats. */
    private fun pass(from: IntArray, to: IntArray, length: Int, lines: Int, radius: Int, step: Int, lineStep: Int) {
        val n = radius * 2 + 1
        for (l in 0 until lines) {
            val at = l * lineStep
            fun p(i: Int) = from[at + i.coerceIn(0, length - 1) * step]
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) p(i).let { r += it shr 16 and 0xFF; g += it shr 8 and 0xFF; b += it and 0xFF }
            for (i in 0 until length) {
                to[at + i * step] = 0xFF000000.toInt() or (r / n shl 16) or (g / n shl 8) or (b / n)
                val add = p(i + radius + 1)
                val drop = p(i - radius)
                r += (add shr 16 and 0xFF) - (drop shr 16 and 0xFF)
                g += (add shr 8 and 0xFF) - (drop shr 8 and 0xFF)
                b += (add and 0xFF) - (drop and 0xFF)
            }
        }
    }
}

/** The page behind the glass. */
@Composable
fun Modifier.mugiBackdrop(own: MangaCover? = null): Modifier {
    val context = LocalContext.current
    val look = MugiGlass.look
    val dial = MugiBackdrop.dial.value
    val book = own ?: dial ?: MugiBackdrop.page.value ?: MugiBackdrop.cover.value
    var now by remember { mutableStateOf(when (look) { MugiLook.BOOK -> MugiBackdrop.cached(book); MugiLook.PICTURE -> MugiBackdrop.mine; else -> null }) }
    var before by remember { mutableStateOf<ImageBitmap?>(null) }
    val turn = remember { Animatable(1f) }
    LaunchedEffect(look, book?.let(MugiBackdrop::key), MugiBackdrop.pictures.intValue) {
        // the dial flies past books: only the one it rests on is worth a picture
        if (dial != null && own == null) kotlinx.coroutines.delay(90)
        val next = when (look) {
            // a cover that can't be had: the book you read gives the colors
            MugiLook.BOOK -> book?.let { MugiBackdrop.of(context, it) } ?: MugiBackdrop.cover.value?.takeIf { it !== book }?.let { MugiBackdrop.of(context, it) }
            MugiLook.PICTURE -> MugiBackdrop.picture(context)
            else -> null
        }
        // a cover that didn't load keeps the last colors
        if (next === now || (next == null && look == MugiLook.BOOK)) return@LaunchedEffect
        before = now
        now = next
        MugiBackdrop.shown.value = next
        turn.snapTo(0f)
        turn.animateTo(1f, tween(450))
        before = null
    }
    return drawBehind { drawMugiBackdrop(look, now, before, turn.value) }
}

private fun DrawScope.drawFilled(image: ImageBitmap, alpha: Float, area: Size = size, filter: androidx.compose.ui.graphics.ColorFilter? = null) {
    val scale = max(area.width / image.width, area.height / image.height)
    val w = (area.width / scale).toInt().coerceIn(1, image.width)
    val h = (area.height / scale).toInt().coerceIn(1, image.height)
    drawImage(
        image, IntOffset((image.width - w) / 2, (image.height - h) / 2), IntSize(w, h), IntOffset.Zero, IntSize(area.width.toInt() + 1, area.height.toInt() + 1),
        alpha = alpha, colorFilter = filter, filterQuality = FilterQuality.High,
    )
}

private fun DrawScope.glow(x: Float, y: Float, radius: Dp, color: Color, solid: Float = 0f) {
    val c = Offset(size.width * x, size.height * y)
    val r = radius.toPx()
    drawCircle(Brush.radialGradient(0f to color, solid to color, 1f to color.copy(alpha = 0f), center = c, radius = r), r, c)
}

internal fun DrawScope.drawMugiBackdrop(look: MugiLook, now: ImageBitmap?, before: ImageBitmap?, turn: Float) {
    // the bar and the words follow [MugiGlass.light]; the page itself is only ever drawn on a glass page
    when (look) {
        MugiLook.BOOK, MugiLook.PICTURE -> {
            val base = Color(0xFF0A0A0A)
            drawRect(base)
            before?.let { drawFilled(it, 1f) }
            now?.let { drawFilled(it, turn) }
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color.Transparent, 1f to base.copy(alpha = 0.58f)))
        }
        MugiLook.COLOR -> {
            drawRect(Color(0xFF070708))
            val c = MugiAccent.now
            glow(0.15f, 0.04f, 420.dp, c.copy(alpha = 0.50f))
            glow(1f, 0.46f, 440.dp, c.copy(alpha = 0.30f))
            glow(0.2f, 1f, 340.dp, c.copy(alpha = 0.20f))
        }
        MugiLook.PAPER -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFFEADFC9), Color(0xFFDECFB2))))
            glow(0.85f, 0f, 420.dp, Color(0xFFF7ECD6))
            glow(0f, 0.75f, 420.dp, Color(0xFFD9C7A6))
        }
        MugiLook.MIST -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFFCFD5DE), Color(0xFFB9C3D0))))
            glow(0.1f, 0.06f, 430.dp, Color(0xFFE6EAF0))
            glow(1f, 0.6f, 440.dp, Color(0xFFA9B6C8))
        }
        MugiLook.SAKURA -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFFFBE3EB), Color(0xFFF3CEDC))))
            glow(0.9f, 0.06f, 400.dp, Color(0xFFF8B7CF))
            glow(0f, 0.6f, 400.dp, Color(0xFFF5C6DA))
            val u = 1.dp.toPx()
            val petal = Path().apply { moveTo(0f, 0f); cubicTo(6 * u, -8 * u, 16 * u, -6 * u, 16 * u, 2 * u); cubicTo(14 * u, 10 * u, 4 * u, 10 * u, 0f, 0f); close() }
            MugiGlass.petals.forEachIndexed { i, (x, y) ->
                withTransform({ translate(size.width * x, size.height * y); rotate(i * 67f % 360f, Offset.Zero); (0.7f + i % 4 * 0.2f).let { scale(it, it, Offset.Zero) } }) {
                    drawPath(petal, if (i % 2 == 0) Color(0xFFF29ABB) else Color(0xFFE97FA8), alpha = 0.4f + i % 3 * 0.15f)
                }
            }
        }
        MugiLook.SUNSET -> {
            drawRect(Brush.verticalGradient(0f to Color(0xFFFBC89C), 0.38f to Color(0xFFF6A98C), 0.68f to Color(0xFFEFA3A0), 1f to Color(0xFFD9A0B8)))
            glow(0.74f, 0.2f, 260.dp, Color(0xFFFFE3A0), 0.18f)
        }
    }
    val shade = MugiGlass.shade(look)
    if (look.light) {
        if (shade > 0f) drawRect(MugiGlass.deep(look), alpha = MugiGlass.DEEP * shade)
    } else if (shade > 0.5f) {
        drawRect(Color.Black, alpha = (shade - 0.5f) * 1.1f)
    } else if (shade < 0.5f) {
        // white words have to stay clear: only a little lighter
        drawRect(Color.White, alpha = (0.5f - shade) * 0.24f)
    }
}

/** A sheet or a bar that has to cover what is under it: the page's own colors, then the glass. */
internal fun Modifier.mugiGlassSolid(shape: Shape): Modifier = clip(shape).drawBehind {
    if (MugiGlass.light) {
        drawRect(MugiGlass.base)
    } else {
        drawRect(Color(0xFF17151A))
        if (MugiGlass.look == MugiLook.COLOR) drawRect(MugiAccent.now.copy(alpha = 0.16f))
        else MugiBackdrop.shown.value?.let { drawFilled(it, 0.62f) }
        drawRect(Color(0x66141218))
    }
    drawMugiGlass(shape, tint = false)
}

/** A book's own colors, blurred once (null until its cover is there). */
@Composable
internal fun rememberMugiBlur(cover: MangaCover): ImageBitmap? {
    val context = LocalContext.current
    val blur by androidx.compose.runtime.produceState(MugiBackdrop.cached(cover), MugiBackdrop.key(cover)) { value = MugiBackdrop.of(context, cover) }
    return blur
}

/** A blurred cover is made dark for whole pages; on a small panel its colors may really be seen. */
private val Vivid = androidx.compose.ui.graphics.ColorFilter.colorMatrix(
    androidx.compose.ui.graphics.ColorMatrix().apply {
        setToSaturation(1.5f)
        timesAssign(androidx.compose.ui.graphics.ColorMatrix().apply { setToScale(1.42f, 1.42f, 1.42f, 1f) })
    },
)

/** A panel in the colors of a book: strong in a dark look, a soft wash of them in a light one. */
internal fun Modifier.mugiColorPanel(blur: ImageBitmap?, shape: Shape): Modifier = clip(shape).drawBehind {
    if (blur != null) {
        drawFilled(blur, 1f, filter = Vivid)
        drawRect(if (MugiGlass.light) Color.White.copy(alpha = 0.56f) else Color.Black.copy(alpha = 0.14f))
    }
    val w = 1.dp.toPx()
    translate(w / 2, w / 2) {
        drawOutline(shape.createOutline(Size(size.width - w, size.height - w), layoutDirection, this), if (MugiGlass.light) Color(0xB3FFFFFF) else Color(0x3DFFFFFF), style = Stroke(w))
    }
}

/** Glass over a book's own colors. [solid]: it lies on a sharp cover, so nothing of that may show through. */
internal fun Modifier.mugiBookGlass(blur: ImageBitmap?, shape: Shape, solid: Boolean = false): Modifier = clip(shape).drawBehind {
    if (MugiGlass.light) {
        if (solid) drawRect(MugiGlass.base.copy(alpha = 0.9f))
    } else {
        if (blur != null) drawFilled(blur, 1f) else if (solid) drawRect(Color(0xE617151A))
        drawRect(Color(0xFF0C0C0E).copy(alpha = if (solid) 0.34f else 0.2f))
    }
    drawMugiGlass(shape, tint = false)
}

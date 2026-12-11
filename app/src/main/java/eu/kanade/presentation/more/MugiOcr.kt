package eu.kanade.presentation.more

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.InputStream
import kotlin.coroutines.resume

/**
 * Optional on-device text recognition for image chapters (manga, manhwa, manhua, webtoons) — for Companion only.
 * ML Kit through Google Play services: Play services downloads the recognition models on first use; the pages are
 * read on the phone and never sent anywhere. Tall webtoon strips are read in slices. When recognition isn't
 * available (no Play services, models not downloaded yet) the chapter is reported, never guessed.
 */
object MugiOcr {

    enum class Script { LATIN, JAPANESE, KOREAN, CHINESE }

    private val clients = HashMap<Script, TextRecognizer>()

    private fun client(s: Script): TextRecognizer = synchronized(clients) {
        clients.getOrPut(s) {
            when (s) {
                Script.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                Script.JAPANESE -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
                Script.KOREAN -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
                Script.CHINESE -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
            }
        }
    }

    /** Pure (tested): slices of a tall image (webtoon strips) that recognition can read. */
    fun slices(width: Int, height: Int, maxSlice: Int = 2400, overlap: Int = 120): List<IntRange> {
        if (height <= 0 || width <= 0) return emptyList()
        if (height <= maxSlice) return listOf(0 until height)
        val out = ArrayList<IntRange>()
        var top = 0
        while (top < height) {
            val bottom = minOf(height, top + maxSlice)
            out += top until bottom
            if (bottom == height) break
            top = bottom - overlap
        }
        return out
    }

    /** Pure (tested): recognised blocks in reading order as paragraphs (one speech bubble / caption each). */
    fun paragraphs(blocks: List<String>): List<String> =
        blocks.map { normalizeCase(it.replace(Regex("\\s*\\n\\s*"), " ").trim()) }.filter { it.length >= 2 && it.any(Char::isLetter) }

    private val common = (
        "a about after again all also am an and any are as at back be because been before being but by can come could day did do " +
            "does done don't down each even ever every for from get go going gone good got had has have he her here him his how i if " +
            "in into is it its just know let like look made make many may me more most much must my never no not now of off oh ok " +
            "okay on once one only or other our out over please really right said say see she should so some still such take tell " +
            "than thank thanks that the their them then there these they thing think this those though time to too two up us very " +
            "wait want was way we well were what when where which while who why will with won't would yeah yes yet you your what's " +
            "it's i'm you're we're they're that's there's can't didn't isn't wasn't aren't i'll i've you'll hey huh ah eh hmm stop " +
            "come run help fight kill dead die life world man woman people everyone someone something nothing anything again first " +
            "last next new old big small great little long own same another enough maybe sure going coming gonna wanna gotta"
        ).split(' ').toHashSet()

    /**
     * Pure (tested): scanlations letter speech in capitals ("WHERE ARE YOU GOING, KAEL?"), which hides names from the
     * name finder. An all-caps bubble is put in sentence case, keeping a capital only for words that aren't common
     * English words — so "Kael" stays a name candidate; Companion still marks it uncertain until it recurs.
     */
    fun normalizeCase(p: String): String {
        val letters = p.filter { it.isLetter() }
        if (letters.length < 4 || letters.count { it.isUpperCase() } < letters.length * 0.8) return p
        var sentenceStart = true
        return Regex("[\\p{L}'’]+|[^\\p{L}'’]+").findAll(p).joinToString("") { m ->
            val w = m.value
            if (!w[0].isLetter()) {
                if (w.any { it == '.' || it == '!' || it == '?' }) sentenceStart = true
                w
            } else {
                val lower = w.lowercase()
                val keepCap = sentenceStart || (lower.replace('’', '\'') !in common && lower.length > 2)
                sentenceStart = false
                if (keepCap) lower.replaceFirstChar { it.uppercase() } else lower
            }
        }
    }

    /** Why recognition can't run on this phone right now (null = it can), in words for the person. */
    fun unavailableReason(context: android.content.Context): String? = runCatching {
        val code = com.google.android.gms.common.GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
        if (code == com.google.android.gms.common.ConnectionResult.SUCCESS) null
        else "Text recognition needs Google Play services, which isn't available on this phone."
    }.getOrElse { "Text recognition needs Google Play services, which isn't available on this phone." }

    // ------------------------------------------------------------------ cache (per profile, on this phone only)

    private fun cacheDir(context: android.content.Context, mangaId: Long) =
        java.io.File(context.filesDir, "mugi_companion/${eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context)}/ocr/$mangaId").apply { mkdirs() }

    /** Recognised text of a chapter, kept so a chapter is never recognised twice (removed with Companion's Clear). */
    fun cached(context: android.content.Context, mangaId: Long, chapterId: Long): String? {
        if (eu.kanade.tachiyomi.vault.Vault.isPrivate(mangaId)) return null // Secret Library: never read back
        return java.io.File(cacheDir(context, mangaId), "$chapterId.txt").takeIf { it.exists() }?.readText()
    }

    fun store(context: android.content.Context, mangaId: Long, chapterId: Long, text: String) {
        if (eu.kanade.tachiyomi.vault.Vault.isPrivate(mangaId)) return
        runCatching { java.io.File(cacheDir(context, mangaId), "$chapterId.txt").writeText(text) }
    }

    fun clear(context: android.content.Context, mangaId: Long) {
        runCatching { cacheDir(context, mangaId).deleteRecursively() }
    }

    private suspend fun recognize(bitmap: Bitmap, s: Script): Text? = suspendCancellableCoroutine { cont ->
        client(s).process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { cont.resume(it) }
            .addOnFailureListener { cont.resume(null) }
    }

    /**
     * The text of one page image (blocks as paragraphs), or null when recognition isn't available. [script] is tried
     * first; when it finds almost nothing the Latin recognizer is tried (most translated pages are in English).
     */
    suspend fun pageText(open: () -> InputStream, script: Script): List<String>? {
        val bytes = runCatching { open().use { it.readBytes() } }.getOrNull() ?: return emptyList()
        return pageTextOf(bytes, script)
    }

    suspend fun pageTextOf(bytes: ByteArray, script: Script): List<String>? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return emptyList()
        // very wide pages are scaled down; tall strips are read slice by slice
        val sample = if (w > 2000) 2 else 1
        val decoder = runCatching { BitmapRegionDecoder.newInstance(bytes, 0, bytes.size) }.getOrNull() ?: return emptyList()
        val out = ArrayList<String>()
        var anyResult = false
        try {
            for (r in slices(w, h)) {
                val bmp = runCatching {
                    decoder.decodeRegion(Rect(0, r.first, w, r.last + 1), BitmapFactory.Options().apply { inSampleSize = sample })
                }.getOrNull() ?: continue
                try {
                    var t = recognize(bmp, script)
                    if (t != null) anyResult = true
                    if (script != Script.LATIN && (t?.text?.length ?: 0) < 12) recognize(bmp, Script.LATIN)?.let { anyResult = true; t = it }
                    t?.textBlocks?.map { it.text }?.let { out += paragraphs(it) }
                } finally {
                    bmp.recycle()
                }
            }
        } finally {
            decoder.recycle()
        }
        return if (anyResult) out else null
    }
}

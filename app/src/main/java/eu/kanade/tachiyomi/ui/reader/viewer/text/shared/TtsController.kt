package eu.kanade.tachiyomi.ui.reader.viewer.text.shared

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.tts.NaturalSpeaker
import eu.kanade.tachiyomi.ui.reader.tts.NaturalText
import eu.kanade.tachiyomi.ui.reader.tts.NaturalVoices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import logcat.LogPriority
import logcat.logcat
import java.util.Locale

class TtsController(
    private val context: Context,
    private val preferences: ReaderPreferences,
    private val scope: CoroutineScope,
    private val callbacks: Callbacks,
) : TextToSpeech.OnInitListener {

    interface Callbacks {
        fun onInitialized(pendingRequest: StartRequest?)
        fun getCurrentPage(): ReaderPage?
        fun onHighlightChunk(chunkIndex: Int, chunk: String, startOffset: Int, paragraphIndex: Int)
        fun onClearHighlights()
        fun onLastChunkDone()
        fun runOnUiThread(action: () -> Unit)
    }

    enum class StartRequest { NORMAL, VIEWPORT }

    private var tts: TextToSpeech? = null
    var ttsInitialized = false
        private set

    var isTtsAutoPlay = false
    var ttsPaused = false

    var ttsChunks: List<String> = emptyList()
        private set
    var ttsChunkParagraphIndexes: List<Int> = emptyList()
        private set
    var ttsChunkStartOffsets: List<Int> = emptyList()
        private set

    var ttsPlaybackChapterIndex: Int = 0
        private set
    var ttsPlaybackChapterId: Long? = null
        private set

    @Volatile var ttsCurrentChunkIndex = 0

    @Volatile var ttsResumeChunkIndex: Int = 0
    var ttsViewportParagraphIndex: Int = 0
    var hasViewportStartOverride: Boolean = false
    var pendingStartRequest: StartRequest? = null

    /** Reads instead of [tts] while [naturalKey] isn't null. */
    private val natural: NaturalSpeaker by lazy {
        NaturalSpeaker(
            context,
            object : NaturalSpeaker.Callbacks {
                override fun onStart(chunk: Int) = onChunkStarted(chunk)
                override fun onDone(chunk: Int) = onChunkDone(chunk)
                override fun onFailed(chunk: Int) = callbacks.runOnUiThread {
                    // stopped or started again in the meantime
                    if (naturalKey == null || natural.isSpeaking) return@runOnUiThread
                    naturalFailed = true
                    naturalKey = null
                    if (!ttsPaused && chunk < ttsChunks.size) speakChunksFrom(chunk)
                }
                override fun onInterrupted() = callbacks.runOnUiThread { pause() }
            },
        )
    }

    /** The natural voice that's reading, or null for the phone's own voice. */
    @Volatile private var naturalKey: Int? = null

    /** They didn't work: the phone's own voice reads until the reader picks a natural voice again. */
    private var naturalFailed = false
    private var naturalLanguage = NaturalText.ANY

    private var waitingForSample = false

    /** A voice's sample plays: two voices at once would be a mess. */
    private val sampleListener: (Boolean) -> Unit = { playing ->
        if (playing) {
            if (isSpeaking()) {
                waitingForSample = true
                pause()
            }
        } else if (waitingForSample) {
            waitingForSample = false
            resume()
        }
    }

    /** What the settings ask for right now, for the text that's loaded. */
    private fun wantedNatural(): Int? {
        if (naturalFailed || !preferences.novelTtsNatural.get() || !NaturalVoices.ready(context)) return null
        naturalLanguage = NaturalText.language(ttsChunks.take(40).joinToString("\n")) ?: return null
        return preferences.novelTtsNaturalVoice.get()
    }

    /** The voice settings changed, maybe in the middle of a chapter: the same paragraph starts again in the new voice. */
    fun onSettingsChanged() {
        naturalFailed = false
        applySettings()
        if (ttsChunks.isEmpty() || !isSpeaking()) return
        // the phone's voice got the whole chapter at once, with the settings of that moment: without starting the
        // paragraph again, a new speed, pitch or voice would only be heard in the next chapter
        val phoneChanged = naturalKey == null && spokenWith != phoneSettings()
        if (wantedNatural() != naturalKey || phoneChanged) startFromChunk(ttsCurrentChunkIndex)
    }

    /** What the phone's voice was told to sound like when it got the text it's reading now. */
    private var spokenWith: List<Any>? = null

    private fun phoneSettings(): List<Any> =
        listOf(preferences.novelTtsVoice.get(), preferences.novelTtsSpeed.get(), preferences.novelTtsPitch.get())

    fun ensureInitialized() {
        if (tts == null) {
            try {
                tts = TextToSpeech(context, this)
                logcat(LogPriority.DEBUG) { "TTS: Initialization started" }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR) { "TTS: Failed to create instance: ${e.message}" }
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsInitialized = true
            applySettings()
            setupListener()
            val pending = pendingStartRequest
            pendingStartRequest = null
            callbacks.runOnUiThread {
                callbacks.onInitialized(pending)
            }
        } else if (preferences.novelTtsNatural.get() && NaturalVoices.ready(context)) {
            // no speech engine on this phone, but the natural voices don't need one
            ttsInitialized = true
            val pending = pendingStartRequest
            pendingStartRequest = null
            callbacks.runOnUiThread { callbacks.onInitialized(pending) }
        } else {
            ttsInitialized = false
            logcat(LogPriority.ERROR) { "TTS initialization failed with status: $status" }
        }
    }

    private fun setupListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                utteranceId?.removePrefix("tts_utterance_")?.toIntOrNull()?.let(::onChunkStarted)
            }

            override fun onDone(utteranceId: String?) {
                onChunkDone(utteranceId?.removePrefix("tts_utterance_")?.toIntOrNull() ?: -1)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                logcat(LogPriority.ERROR) { "TTS error on utterance: $utteranceId" }
            }
        })
    }

    private fun onChunkStarted(chunkIndex: Int) {
        ttsCurrentChunkIndex = chunkIndex
        if (preferences.novelTtsEnableHighlight.get()) {
            val chunk = ttsChunks.getOrNull(chunkIndex) ?: return
            val startOffset = ttsChunkStartOffsets.getOrElse(chunkIndex) { 0 }
            val paragraphIndex = ttsChunkParagraphIndexes.getOrElse(chunkIndex) { chunkIndex }
            callbacks.runOnUiThread {
                callbacks.onHighlightChunk(chunkIndex, chunk, startOffset, paragraphIndex)
            }
        }
    }

    private fun onChunkDone(finishedIndex: Int) {
        val isLastChunk = finishedIndex >= ttsChunks.size - 1
        if (isLastChunk && isTtsAutoPlay && preferences.novelTtsAutoNextChapter.get()) {
            callbacks.runOnUiThread {
                scope.launch {
                    delay(LAST_CHUNK_DONE_DELAY_MS)
                    if (!isSpeaking()) {
                        callbacks.onLastChunkDone()
                    }
                }
            }
        } else if (isLastChunk) {
            callbacks.runOnUiThread {
                callbacks.onClearHighlights()
            }
        }
    }

    /**
     * Shift the cached playback chapter index when chapters are removed from the front of the
     * loaded queue (TTS chapter trimming). [ttsPlaybackChapterId] is unaffected, so id-based
     * lookups stay correct regardless. Floors at 0.
     */
    fun shiftPlaybackChapterIndex(removedFromFront: Int) {
        ttsPlaybackChapterIndex = (ttsPlaybackChapterIndex - removedFromFront).coerceAtLeast(0)
    }

    fun speak(text: String, chapterIndex: Int = 0, chapterId: Long? = null) {
        if (!ttsInitialized || tts == null) {
            logcat(LogPriority.WARN) { "TTS not initialized, cannot speak" }
            return
        }
        ttsPlaybackChapterIndex = chapterIndex
        ttsPlaybackChapterId = chapterId
        applySettings()
        ttsPaused = false

        val maxLength = TextToSpeech.getMaxSpeechInputLength().takeIf { it > 0 } ?: 4000
        val paragraphs = TtsTextUtils.newlineParagraphBounds(text).map { (start, end) -> text.substring(start, end) }
        val chunkParagraphIndexes = mutableListOf<Int>()

        val chunks = if (paragraphs.size > 1) {
            paragraphs.flatMapIndexed { paragraphIndex, para ->
                val c = if (para.length <= maxLength) {
                    listOf(para)
                } else {
                    TtsTextUtils.splitTextForTts(para, maxLength)
                }
                repeat(c.size) { chunkParagraphIndexes.add(paragraphIndex) }
                c
            }
        } else if (text.length <= maxLength) {
            chunkParagraphIndexes.add(0)
            listOf(text)
        } else {
            val c = TtsTextUtils.splitTextForTts(text, maxLength)
            repeat(c.size) { chunkParagraphIndexes.add(0) }
            c
        }
        ttsChunks = chunks
        ttsChunkParagraphIndexes = chunkParagraphIndexes

        // Compute char offset per chunk so Spannable-based highlight can locate the right occurrence.
        val offsets = mutableListOf<Int>()
        var searchFrom = 0
        for (chunk in ttsChunks) {
            val idx = text.indexOf(chunk, searchFrom)
            if (idx >= 0) {
                offsets.add(idx)
                searchFrom = idx + chunk.length
            } else {
                offsets.add(searchFrom)
            }
        }
        ttsChunkStartOffsets = offsets

        ttsCurrentChunkIndex = 0
        val startIndex = if (hasViewportStartOverride) {
            ttsChunkParagraphIndexes.indexOfFirst { it >= ttsViewportParagraphIndex }
                .takeIf { it >= 0 } ?: 0
        } else {
            0
        }
        hasViewportStartOverride = false

        speakChunksFrom(startIndex.coerceIn(0, (ttsChunks.size - 1).coerceAtLeast(0)))
    }

    fun speakChunksFrom(startIndex: Int) {
        if (ttsChunks.isEmpty() || startIndex >= ttsChunks.size) return
        silence()
        NaturalVoices.onSample = sampleListener
        naturalKey = wantedNatural()
        naturalKey?.let { voice ->
            natural.setSpeed(preferences.novelTtsSpeed.get())
            natural.play(ttsChunks, startIndex, voice, naturalLanguage)
            return
        }
        applySettings()
        spokenWith = phoneSettings()
        ttsChunks.drop(startIndex).forEachIndexed { i, chunk ->
            val actualIndex = startIndex + i
            val mode = if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts?.speak(chunk, mode, null, "tts_utterance_$actualIndex")
        }
    }

    fun pause() {
        if (isSpeaking()) {
            ttsPaused = true
            ttsResumeChunkIndex = ttsCurrentChunkIndex
            silence()
        }
    }

    fun resume() {
        if (ttsPaused && ttsChunks.isNotEmpty()) {
            ttsPaused = false
            speakChunksFrom(ttsResumeChunkIndex)
        }
    }

    fun stop() {
        isTtsAutoPlay = false
        ttsPaused = false
        waitingForSample = false
        pendingStartRequest = null
        ttsChunks = emptyList()
        ttsChunkParagraphIndexes = emptyList()
        ttsChunkStartOffsets = emptyList()
        ttsCurrentChunkIndex = 0
        ttsResumeChunkIndex = 0
        hasViewportStartOverride = false
        silence()
        ttsPlaybackChapterIndex = 0
        ttsPlaybackChapterId = null
        callbacks.runOnUiThread { callbacks.onClearHighlights() }
    }

    fun stepParagraph(delta: Int, onEmpty: () -> Unit) {
        if (delta == 0) return
        if (ttsChunks.isEmpty()) {
            onEmpty()
            return
        }

        val target = TtsTextUtils.computeTtsStepTargetChunk(
            delta,
            ttsPaused,
            ttsResumeChunkIndex,
            ttsCurrentChunkIndex,
            ttsChunks,
            ttsChunkParagraphIndexes,
        )
        startFromChunk(target)
    }

    /**
     * Jumps directly to the first chunk of [paragraphIndex] (a media-notification seek, or any
     * future direct paragraph-jump caller) - as opposed to [stepParagraph]'s relative +/-1 move.
     * No-ops if nothing is loaded; clamps past the end to the last chunk.
     */
    fun seekToParagraph(paragraphIndex: Int) {
        if (ttsChunks.isEmpty()) return
        val target = ttsChunkParagraphIndexes.indexOfFirst { it >= paragraphIndex }
            .takeIf { it >= 0 } ?: (ttsChunks.size - 1)
        startFromChunk(target)
    }

    private fun startFromChunk(target: Int) {
        ttsResumeChunkIndex = target
        ttsCurrentChunkIndex = target
        ttsPaused = false
        silence()
        speakChunksFrom(target)
    }

    /** Whichever voice is reading stops. */
    private fun silence() {
        if (naturalKey != null) natural.stop()
        naturalKey = null
        if (ttsInitialized) tts?.stop()
    }

    fun isSpeaking(): Boolean =
        ttsInitialized && if (naturalKey != null) natural.isSpeaking else tts?.isSpeaking == true

    fun isPaused(): Boolean = ttsPaused
    fun isStarting(): Boolean =
        pendingStartRequest != null || (!ttsInitialized && tts != null) || (ttsChunks.isEmpty() && isTtsAutoPlay)

    /**
     * Current (paragraphIndex, paragraphCount) - distinct from chunk index/count: a paragraph too
     * long for a single TTS utterance splits into multiple chunks (see [speak]), so paragraph
     * count is always <= chunk count. Used by the media notification for a "paragraph N of M"
     * display and as the seek-bar's position/duration basis.
     */
    fun getParagraphProgress(): Pair<Int, Int> {
        if (ttsChunks.isEmpty()) return 0 to 0
        val current = (if (ttsPaused) ttsResumeChunkIndex else ttsCurrentChunkIndex)
            .coerceIn(0, ttsChunks.size - 1)
        val paragraphIndex = ttsChunkParagraphIndexes.getOrElse(current) { current }
        val paragraphCount = (ttsChunkParagraphIndexes.maxOrNull() ?: current) + 1
        return paragraphIndex to paragraphCount
    }

    fun applySettings() {
        if (naturalKey != null) natural.setSpeed(preferences.novelTtsSpeed.get())
        tts?.let { engine ->
            val voicePref = preferences.novelTtsVoice.get()
            if (voicePref.isNotEmpty()) {
                val selected = engine.voices?.find { it.name == voicePref }
                if (selected != null) {
                    engine.voice = selected
                } else {
                    try {
                        engine.language = Locale.forLanguageTag(voicePref)
                    } catch (e: Exception) {
                        engine.language = Locale.getDefault()
                    }
                }
            } else {
                // the voice you picked in Android's own settings, not just any voice in your language
                val own = runCatching { engine.defaultVoice }.getOrNull()
                if (own != null) engine.voice = own else engine.language = Locale.getDefault()
            }
            engine.setSpeechRate(preferences.novelTtsSpeed.get())
            engine.setPitch(preferences.novelTtsPitch.get().coerceIn(0.5f, 2f))
        }
    }

    fun getAvailableVoices(): List<Pair<String, String>> =
        tts?.voices?.map { voice ->
            Pair(voice.name, "${voice.locale.displayLanguage} (${voice.name})")
        }?.sortedBy { it.second } ?: emptyList()

    fun getCurrentVoiceName(): String =
        tts?.voice?.name ?: preferences.novelTtsVoice.get()

    fun destroy() {
        if (NaturalVoices.onSample === sampleListener) NaturalVoices.onSample = null
        silence()
        callbacks.runOnUiThread { callbacks.onClearHighlights() }
        tts?.shutdown()
        tts = null
        ttsInitialized = false
    }

    companion object {
        private const val LAST_CHUNK_DONE_DELAY_MS = 500L
    }
}

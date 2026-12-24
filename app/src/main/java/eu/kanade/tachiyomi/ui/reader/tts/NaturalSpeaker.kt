package eu.kanade.tachiyomi.ui.reader.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import logcat.LogPriority
import logcat.logcat
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max

/**
 * Reads a chapter's chunks aloud with [NaturalEngine]. One thread makes the sound a little ahead, another plays it, so
 * there's no wait between sentences. The callbacks come from those threads, like the phone's own TextToSpeech.
 */
class NaturalSpeaker(context: Context, private val callbacks: Callbacks) {

    interface Callbacks {
        fun onStart(chunk: Int)
        fun onDone(chunk: Int)

        /** The voices don't work on this phone right now; [chunk] is the first one not read. */
        fun onFailed(chunk: Int)

        /** A call, or another app started playing. */
        fun onInterrupted()
    }

    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Volatile private var current: Reading? = null

    @Volatile private var speed = 1f

    val isSpeaking: Boolean get() = current?.over == false

    private val sound = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(sound)
        .setOnAudioFocusChangeListener(
            { change ->
                // a notification's ping (CAN_DUCK) is no reason to stop reading
                val gone = change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                if (gone && isSpeaking) callbacks.onInterrupted()
            },
            main,
        )
        .build()

    /**
     * Works at once, also in the middle of a sentence. There's no pitch on purpose: it made these voices sound like
     * chipmunks (owner, Dec 23).
     */
    fun setSpeed(speed: Float) {
        this.speed = speed.coerceIn(0.5f, 6f)
    }

    fun play(chunks: List<String>, from: Int, voice: Int, language: String) {
        current?.stop()
        if (from !in chunks.indices) return
        audio.requestAudioFocus(focus)
        current = Reading(chunks, from, voice, language).also { it.start() }
    }

    fun stop() {
        current?.stop()
        current = null
        audio.abandonAudioFocusRequest(focus)
    }

    /** One stretch of sound, spoken at [pace]. [first] = the chunk starts here, [last] = it ends here. */
    private class Piece(val chunk: Int, val sound: ShortArray, val pace: Float, val first: Boolean, val last: Boolean)

    private inner class Reading(val chunks: List<String>, val from: Int, val voice: Int, val language: String) {
        @Volatile var over = false

        @Volatile private var stopped = false

        @Volatile private var failedAt = -1

        @Volatile private var made = false
        private val ahead = ArrayBlockingQueue<Piece>(3)
        private val awake = (app.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mugiverse:read-aloud").apply { setReferenceCounted(false) }

        fun start() {
            Thread(::make, "read-aloud-voice").start()
            Thread(::play, "read-aloud-sound").start()
        }

        fun stop() {
            stopped = true
            over = true
        }

        private fun make() {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            var at = from
            try {
                Shared.use(app) { engine ->
                    while (at < chunks.size && !stopped) {
                        val pieces = NaturalText.pieces(chunks[at], language)
                        // "* * *" is a pause in the story
                        if (pieces.isEmpty()) put(Piece(at, ShortArray(PAUSE * 2), speed.coerceIn(NaturalEngine.PACES), first = true, last = true))
                        pieces.forEachIndexed { i, text ->
                            if (stopped) return@use
                            awake.acquire(3 * 60_000L)
                            val began = SystemClock.elapsedRealtime()
                            val steps = Shared.steps
                            // the voice itself speaks quicker or slower; only what's beyond that is stretched
                            val pace = speed.coerceIn(NaturalEngine.PACES)
                            val sound = engine.say(text, language, voice, steps, pace) { !stopped } ?: return@use
                            Shared.learn(steps, SystemClock.elapsedRealtime() - began, sound.size, speed / pace)
                            val last = i == pieces.lastIndex
                            put(Piece(at, sound.copyOf(sound.size + if (last) PAUSE else PAUSE / 2), pace, first = i == 0, last = last))
                        }
                        at++
                    }
                }
            } catch (e: Throwable) {
                // also OutOfMemoryError and a missing native library: the phone's own voice takes over
                logcat(LogPriority.ERROR) { "Natural voice: ${e.javaClass.simpleName} ${e.message}" }
                failedAt = at
            }
            made = true
        }

        private fun put(piece: Piece) {
            while (!stopped && !ahead.offer(piece, 100, TimeUnit.MILLISECONDS)) Unit
        }

        private fun play() {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            var track: AudioTrack? = null
            var reached = from - 1
            var broken = false
            try {
                val t = track()
                track = t
                var written = 0
                var set = 1f
                t.play()
                while (!stopped) {
                    val piece = ahead.poll(100, TimeUnit.MILLISECONDS)
                    if (piece == null) {
                        if (made && ahead.isEmpty()) break
                        continue
                    }
                    if (piece.first) callbacks.onStart(piece.chunk)
                    var at = 0
                    while (at < piece.sound.size && !stopped) {
                        val want = speed / piece.pace
                        if (abs(want - set) > 0.01f) {
                            runCatching { t.playbackParams = PlaybackParams().allowDefaults().setSpeed(want).setPitch(1f) }
                            set = want
                        }
                        val n = t.write(piece.sound, at, minOf(BLOCK, piece.sound.size - at))
                        if (n < 0) error("AudioTrack said $n")
                        at += n
                        written += n
                    }
                    if (stopped) break
                    if (piece.last) {
                        reached = piece.chunk
                        // the very last one is done when it has been heard, not when it has been handed over
                        if (piece.chunk < chunks.lastIndex) callbacks.onDone(piece.chunk)
                    }
                }
                if (!stopped) {
                    // silence behind it pushes the last words out (a stopped track no longer says how far it is)
                    t.write(ShortArray(t.bufferSizeInFrames), 0, t.bufferSizeInFrames)
                    val patience = SystemClock.elapsedRealtime() + 4_000
                    while (!stopped && t.playbackHeadPosition < written && SystemClock.elapsedRealtime() < patience) Thread.sleep(20)
                }
            } catch (e: Throwable) {
                logcat(LogPriority.ERROR) { "Natural voice sound: ${e.javaClass.simpleName} ${e.message}" }
                broken = true
            } finally {
                runCatching {
                    track?.pause()
                    track?.flush()
                }
                track?.release()
                if (awake.isHeld) awake.release()
            }
            if (stopped) return
            stopped = true
            over = true
            when {
                failedAt >= 0 -> callbacks.onFailed(failedAt)
                broken -> callbacks.onFailed((reached + 1).coerceAtMost(chunks.lastIndex))
                else -> callbacks.onDone(chunks.lastIndex)
            }
        }

        private fun track(): AudioTrack {
            val least = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            return AudioTrack.Builder()
                .setAudioAttributes(sound)
                .setAudioFormat(
                    AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                )
                // seven times the least, so that 6x speed has enough to read from
                .setBufferSizeInBytes(max(least * 7, RATE))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }
    }

    /** The engine is big, so all readers share one. It goes when nothing has been read for a while. */
    internal object Shared {
        private val main = Handler(Looper.getMainLooper())
        private val lock = Any()
        private var engine: NaturalEngine? = null
        private var users = 0

        /** Quick at first; better once the phone has shown it keeps up easily. */
        @Volatile var steps = QUICK
            private set

        private val let = Runnable {
            // closing waits for a voice that's still being made, so never on the screen's own thread
            Thread { synchronized(lock) { if (users == 0) close() } }.start()
        }

        fun use(app: Context, block: (NaturalEngine) -> Unit) {
            main.removeCallbacks(let)
            synchronized(lock) {
                users++
                try {
                    block(engine ?: NaturalEngine(NaturalVoices.dir(app)).also { engine = it })
                } catch (e: Throwable) {
                    close()
                    throw e
                } finally {
                    users--
                    main.removeCallbacks(let)
                    main.postDelayed(let, 90_000)
                }
            }
        }

        /** For Delete: once this returns, no file is in use. */
        fun release() = synchronized(lock) { close() }

        private fun close() {
            engine?.close()
            engine = null
        }

        fun learn(steps: Int, tookMs: Long, samples: Int, speed: Float) {
            if (samples < RATE) return
            val perStep = tookMs.toFloat() / steps
            val playsMs = samples * 1000f / RATE / speed
            this.steps = if (perStep * FINE < playsMs * 0.6f) FINE else QUICK
        }

        private const val QUICK = 5
        private const val FINE = 8
    }

    companion object {
        private const val RATE = NaturalEngine.SAMPLE_RATE
        private const val BLOCK = 4096

        /** After a paragraph; half of it between sentences. */
        private const val PAUSE = RATE * 2 / 5
    }
}

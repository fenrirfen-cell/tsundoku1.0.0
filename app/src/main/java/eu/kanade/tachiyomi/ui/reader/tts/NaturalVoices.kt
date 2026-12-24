package eu.kanade.tachiyomi.ui.reader.tts

import android.app.ActivityManager
import android.content.Context
import android.media.MediaPlayer
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import logcat.LogPriority
import logcat.logcat
import mihon.core.archive.ArchiveReader
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * The natural voices for read-aloud: one optional download with ten voices, kept on the phone. Nothing is fetched
 * until the reader taps Download, and Delete takes all of it away again.
 */
object NaturalVoices {

    class Voice(val id: Int, val name: String, val about: String)

    /** In the order of the model's voice file (F1 to F5, M1 to M5); the names are ours. */
    val all = listOf(
        Voice(0, "Luna", "Woman"),
        Voice(1, "Ivy", "Woman"),
        Voice(2, "Nora", "Woman, lower"),
        Voice(3, "Mia", "Woman, quicker"),
        Voice(4, "Wren", "Woman, lowest"),
        Voice(5, "Leo", "Man, higher"),
        Voice(6, "Rowan", "Man, deep"),
        Voice(7, "Finn", "Man, quicker"),
        Voice(8, "Hugo", "Man"),
        Voice(9, "Arlo", "Man, deepest"),
    )

    sealed interface State {
        data object Absent : State
        data class Downloading(val part: Float) : State
        data object Unpacking : State
        data object Ready : State
        data class Failed(val why: String) : State
    }

    const val DOWNLOAD_MB = 129
    private const val URL_VOICES =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/sherpa-onnx-supertonic-3-tts-int8-2026-05-11.tar.bz2"
    private const val SIZE = 128_774_318L
    private const val SHA256 = "82fa96f91c4ef8abaae3a14a3f4153facf88bed821d1f7331cec2700f432c427"

    /** Room for the download and the unpacked voices side by side. */
    private const val ROOM = 320L * 1024 * 1024

    private val _state = MutableStateFlow<State>(State.Absent)
    val state: StateFlow<State> = _state.asStateFlow()

    private val lock = Any()
    private var worker: Thread? = null

    @Volatile private var cancelled = false

    fun dir(context: Context) = File(context.noBackupFilesDir, "natural-voices/supertonic-3")
    private fun parcel(context: Context) = File(context.noBackupFilesDir, "natural-voices/download.part")

    fun ready(context: Context): Boolean = NaturalEngine.FILES.all { (name, size) -> File(dir(context), name).length() == size }

    /** Phones with very little memory would close the reader to make room for the voices. */
    fun fits(context: Context): Boolean =
        !(context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice

    fun refresh(context: Context) {
        synchronized(lock) {
            if (worker != null) return
            if (ready(context)) _state.value = State.Ready else if (_state.value == State.Ready) _state.value = State.Absent
        }
    }

    /** How much of an earlier, interrupted download is still there: it carries on from that point. */
    fun started(context: Context): Boolean = parcel(context).length() > 0

    fun download(context: Context) {
        val app = context.applicationContext
        synchronized(lock) {
            if (worker != null) return
            cancelled = false
            _state.value = State.Downloading(parcel(app).length().toFloat() / SIZE)
            worker = Thread({ work(app) }, "natural-voices").also { it.start() }
        }
    }

    /** Stops the download; what's there already is kept for next time. */
    fun cancel() {
        cancelled = true
    }

    /** Removes the voices and anything half downloaded. */
    fun delete(context: Context) {
        val app = context.applicationContext
        synchronized(lock) {
            if (worker != null) return
            _state.value = State.Absent
            worker = Thread(
                {
                    // waits until nothing is being read with them
                    NaturalSpeaker.Shared.release()
                    File(app.noBackupFilesDir, "natural-voices").deleteRecursively()
                    synchronized(lock) { worker = null }
                },
                "natural-voices",
            ).also { it.start() }
        }
    }

    private class Stopped : Exception()
    private class Problem(message: String) : Exception(message)

    private fun work(app: Context) {
        val end = try {
            if (!ready(app)) {
                fetch(app)
                _state.value = State.Unpacking
                unpack(app)
            }
            State.Ready
        } catch (e: Stopped) {
            State.Absent
        } catch (e: Problem) {
            State.Failed(e.message.orEmpty())
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR) { "Natural voices: ${e.javaClass.simpleName} ${e.message}" }
            State.Failed("The download stopped. Check your connection and try again: it carries on where it left off.")
        }
        synchronized(lock) {
            worker = null
            _state.value = end
        }
    }

    private fun fetch(app: Context) {
        val file = parcel(app)
        file.parentFile?.mkdirs()
        if (file.length() > SIZE) file.delete()
        if (file.parentFile!!.usableSpace < ROOM - file.length()) throw Problem("Not enough free space. The voices need about 300 MB while they install.")
        if (file.length() < SIZE) {
            val conn = URL(URL_VOICES).openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            if (file.length() > 0) conn.setRequestProperty("Range", "bytes=${file.length()}-")
            try {
                val more = when (conn.responseCode) {
                    HttpURLConnection.HTTP_PARTIAL -> true
                    HttpURLConnection.HTTP_OK -> false
                    else -> throw Problem("The voices can't be reached right now. Try again later.")
                }
                var have = if (more) file.length() else 0L
                FileOutputStream(file, more).use { out ->
                    conn.inputStream.use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (cancelled) throw Stopped()
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            have += n
                            _state.value = State.Downloading((have.toFloat() / SIZE).coerceAtMost(1f))
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
        }
        // only the exact file we tested is ever opened
        if (file.length() < SIZE) error("Cut off at ${file.length()}")
        if (hash(file) != SHA256) {
            file.delete()
            throw Problem("The download was damaged. Try again.")
        }
    }

    private fun hash(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun unpack(app: Context) {
        val into = File(app.noBackupFilesDir, "natural-voices/new")
        into.deleteRecursively()
        into.mkdirs()
        ParcelFileDescriptor.open(parcel(app), ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            ArchiveReader(pfd).use { archive ->
                archive.forEachFile { entry, input ->
                    if (cancelled) throw Stopped()
                    // by our own list of names, so nothing in the archive can choose where it lands
                    val name = entry.name.substringAfterLast('/')
                    if (name in NaturalEngine.FILES) File(into, name).outputStream().use { input.copyTo(it, 64 * 1024) }
                }
            }
        }
        if (NaturalEngine.FILES.any { (name, size) -> File(into, name).length() != size }) error("Unpacked wrong")
        val dir = dir(app)
        dir.deleteRecursively()
        if (!into.renameTo(dir)) error("Could not move the voices")
        parcel(app).delete()
    }

    // The short samples come with the app, so every voice can be heard before downloading anything.

    private var player: MediaPlayer? = null
    private val _sampling = MutableStateFlow<Int?>(null)

    /** The voice whose sample is playing. */
    val sampling: StateFlow<Int?> = _sampling.asStateFlow()

    /** The chapter being read aloud waits while a sample plays: true when one starts, false when it's over. */
    var onSample: ((Boolean) -> Unit)? = null

    fun sample(context: Context, voice: Int) {
        if (_sampling.value == voice) return stopSample()
        letGo()
        onSample?.invoke(true)
        val p = MediaPlayer()
        try {
            context.assets.openFd("natural_voices/$voice.ogg").use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            p.setOnCompletionListener { if (player === p) stopSample() }
            p.prepare()
            p.start()
            player = p
            _sampling.value = voice
        } catch (e: Exception) {
            p.release()
            onSample?.invoke(false)
            logcat(LogPriority.ERROR) { "Natural voices: sample $voice: ${e.message}" }
        }
    }

    fun stopSample() {
        if (_sampling.value == null) return
        letGo()
        onSample?.invoke(false)
    }

    private fun letGo() {
        player?.release()
        player = null
        _sampling.value = null
    }
}

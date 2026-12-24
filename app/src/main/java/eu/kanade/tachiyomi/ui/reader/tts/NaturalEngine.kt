package eu.kanade.tachiyomi.ui.reader.tts

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.Random
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Supertonic 3 (Supertone Inc., sample code MIT, model OpenRAIL-M) with ONNX Runtime, in the int8 build made by the
 * sherpa-onnx project. Everything runs on the phone. Not thread-safe: one caller at a time.
 */
internal class NaturalEngine(dir: File) : Closeable {

    private val env = OrtEnvironment.getEnvironment()
    private val open = ArrayList<OrtSession>()

    private val duration: OrtSession
    private val textEncoder: OrtSession
    private val estimator: OrtSession
    private val vocoder: OrtSession

    private val index: IntArray
    private val styles: FloatArray
    private val styleShape: LongArray
    private val paces: FloatArray
    private val paceShape: LongArray

    init {
        try {
            duration = session(File(dir, "duration_predictor.int8.onnx"))
            textEncoder = session(File(dir, "text_encoder.int8.onnx"))
            estimator = session(File(dir, "vector_estimator.int8.onnx"))
            vocoder = session(File(dir, "vocoder.int8.onnx"))

            val chars = little(File(dir, "unicode_indexer.bin")).asIntBuffer()
            index = IntArray(chars.remaining()).also { chars.get(it) }

            // six sizes, then every voice's sound, then every voice's pace
            val voices = little(File(dir, "voice.bin"))
            val sizes = LongArray(6) { voices.getLong() }
            val floats = voices.slice().order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            styleShape = longArrayOf(1, sizes[1], sizes[2])
            paceShape = longArrayOf(1, sizes[4], sizes[5])
            styles = FloatArray((sizes[0] * sizes[1] * sizes[2]).toInt()).also { floats.get(it) }
            paces = FloatArray((sizes[3] * sizes[4] * sizes[5]).toInt()).also { floats.get(it) }
        } catch (e: Throwable) {
            close()
            throw e
        }
    }

    private fun session(file: File): OrtSession = OrtSession.SessionOptions().use { o ->
        o.setIntraOpNumThreads((Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4))
        o.setInterOpNumThreads(1)
        env.createSession(file.path, o).also { open.add(it) }
    }

    /**
     * [text] (one piece from [NaturalText.pieces]) in voice [voice], as [SAMPLE_RATE] mono sound with the silence at
     * both ends cut short. [pace]: 1.2 = a fifth quicker, spoken that way, so it keeps its own pitch (see [PACES]).
     * More [steps] sound better and take longer. Null when [go] said to stop.
     */
    fun say(text: String, language: String, voice: Int, steps: Int, pace: Float = 1f, go: () -> Boolean): ShortArray? {
        val ids = NaturalText.ids(NaturalText.prepare(text, language), index)
        if (ids.isEmpty()) return ShortArray(0)
        val tempo = pace.coerceIn(PACES)
        val held = ArrayList<OnnxTensor>()
        fun floats(data: FloatArray, vararg shape: Long) =
            OnnxTensor.createTensor(env, FloatBuffer.wrap(data), shape).also { held.add(it) }
        try {
            val textIds = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1, ids.size.toLong())).also { held.add(it) }
            val textMask = floats(FloatArray(ids.size) { 1f }, 1, 1, ids.size.toLong())
            val style = floats(slice(styles, styleShape, voice), *styleShape)
            val rhythm = floats(slice(paces, paceShape, voice), *paceShape)

            val seconds = duration.run(mapOf("text_ids" to textIds, "style_dp" to rhythm, "text_mask" to textMask))
                .use { (it.get(0) as OnnxTensor).floatBuffer.get(0) } / (PACE * tempo)
            if (!seconds.isFinite() || seconds <= 0f || seconds > MAX_SECONDS) error("Unlikely length: $seconds s")
            val samples = max((seconds * SAMPLE_RATE).toInt(), 1)
            val length = (samples + FRAME - 1) / FRAME
            if (!go()) return null

            textEncoder.run(mapOf("text_ids" to textIds, "style_ttl" to style, "text_mask" to textMask)).use { encoded ->
                val meaning = encoded.get(0) as OnnxTensor
                val mask = floats(FloatArray(length) { 1f }, 1, 1, length.toLong())
                val total = floats(floatArrayOf(steps.toFloat()), 1)
                val random = Random()
                val shape = longArrayOf(1, LATENT.toLong(), length.toLong())
                var latent = FloatArray(LATENT * length) { random.nextGaussian().toFloat() }
                for (step in 0 until steps) {
                    if (!go()) return null
                    OnnxTensor.createTensor(env, FloatBuffer.wrap(latent), shape).use { noisy ->
                        OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(step.toFloat())), longArrayOf(1)).use { now ->
                            estimator.run(
                                mapOf(
                                    "noisy_latent" to noisy, "text_emb" to meaning, "style_ttl" to style, "latent_mask" to mask,
                                    "text_mask" to textMask, "current_step" to now, "total_step" to total,
                                ),
                            ).use { latent = array(it.get(0) as OnnxTensor) }
                        }
                    }
                }
                if (!go()) return null
                OnnxTensor.createTensor(env, FloatBuffer.wrap(latent), shape).use { done ->
                    vocoder.run(mapOf("latent" to done)).use { return sound(array(it.get(0) as OnnxTensor), samples) }
                }
            }
        } finally {
            held.forEach { runCatching { it.close() } }
        }
    }

    private fun slice(all: FloatArray, shape: LongArray, voice: Int): FloatArray {
        val size = (shape[1] * shape[2]).toInt()
        val at = voice.coerceIn(0, all.size / size - 1) * size
        return all.copyOfRange(at, at + size)
    }

    private fun array(t: OnnxTensor): FloatArray = t.floatBuffer.let { b -> FloatArray(b.remaining()).also { b.get(it) } }

    override fun close() {
        open.forEach { runCatching { it.close() } }
        open.clear()
    }

    companion object {
        const val SAMPLE_RATE = 44100

        /** Files the engine needs, with their sizes in the build we download. */
        val FILES = mapOf(
            "duration_predictor.int8.onnx" to 3_700_147L,
            "text_encoder.int8.onnx" to 36_416_150L,
            "vector_estimator.int8.onnx" to 78_400_833L,
            "vocoder.int8.onnx" to 25_991_073L,
            "unicode_indexer.bin" to 262_144L,
            "voice.bin" to 517_168L,
        )

        /** The pace the voices were tuned for. */
        private const val PACE = 1.05f

        /** What the voices can speak clearly by themselves; quicker than this, words go missing. */
        val PACES = 0.75f..1.3f
        private const val MAX_SECONDS = 90f
        private const val FRAME = 3072
        private const val LATENT = 144

        private const val QUIET = 0.008f

        private fun little(file: File): ByteBuffer = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)

        /** The first [samples] of [wave], louder (the model speaks softly), without the long silence at both ends. */
        internal fun sound(wave: FloatArray, samples: Int): ShortArray {
            val end = min(samples, wave.size)
            var first = 0
            while (first < end && abs(wave[first]) < QUIET) first++
            if (first == end) return ShortArray(0)
            var last = end - 1
            while (last > first && abs(wave[last]) < QUIET) last--
            val from = max(0, first - SAMPLE_RATE / 20)
            val to = min(end, last + SAMPLE_RATE / 8)
            return ShortArray(to - from) { i ->
                // soft at the top: a loud moment bends instead of cracking
                val x = wave[from + i] * GAIN
                val a = abs(x)
                val y = if (a <= KNEE) a else KNEE + (1f - KNEE) * (1f - 1f / (1f + (a - KNEE) / (1f - KNEE)))
                (if (x < 0) -y * 32767f else y * 32767f).toInt().toShort()
            }
        }

        private const val GAIN = 2f
        private const val KNEE = 0.7f
    }
}

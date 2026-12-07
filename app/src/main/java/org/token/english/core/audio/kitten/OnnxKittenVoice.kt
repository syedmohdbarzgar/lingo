package org.token.english.core.audio.kitten

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * Speaks a sentence with the Kitten model that was downloaded into this app's storage.
 *
 * The whole recipe is the reference implementation's, and every step of it is tested elsewhere:
 * [KittenPhonemizer] turns text into the archive's phoneme alphabet, [KittenTokens] brackets the ids
 * the way the model was trained, the style row comes from the voice pack by token count, and
 * [KittenAudio] applies the duration trim, the fades and the 24 kHz WAV. What is left here is the ONNX
 * session itself — the one part that cannot run in a JVM unit test, and the part that is worth keeping
 * as thin as it now is.
 *
 * A model that cannot be read, or a session that fails, returns `null`/`false` rather than speaking
 * noise: the caller falls back to the device's own engine, which is what the learner had before.
 */
class OnnxKittenVoice(
    private val library: KittenModelLibrary,
    private val cacheDir: File,
) : Closeable {

    private val config: KittenModelLibrary.Config? = library.config()
    private val vocab: Map<String, Int>? = library.vocab()
    private val lexicon: KittenLexicon? by lazy {
        KittenLexicon.fromFile(File(library.directory, LEXICON_FILE))
    }
    private val phonemizer: KittenPhonemizer? by lazy {
        val words = lexicon ?: return@lazy null
        val alphabet = vocab ?: return@lazy null
        KittenPhonemizer(words, alphabet)
    }

    private var session: OrtSession? = null
    private var styles: Map<String, FloatMatrix> = emptyMap()

    /** True when the archive holds everything synthesis reads. */
    val isReady: Boolean
        get() {
            val config = config ?: return false
            if (vocab == null || lexicon == null) return false
            return File(library.directory, config.graph).isFile
        }

    /**
     * Synthesises [text] into a WAV at [output], and says what it could not pronounce.
     *
     * A false `spoken` leaves the caller with nothing to play; [KittenSynthesis.skipped] is meaningful
     * even then, because "the voice read three of your four words" is the answer a learner needs.
     */
    fun synthesize(text: String, voiceKey: String?, speed: Float, output: File): KittenSynthesis {
        val config = config ?: return KittenSynthesis.Failed
        val alphabet = vocab ?: return KittenSynthesis.Failed
        val phonemizer = phonemizer ?: return KittenSynthesis.Failed
        val report = phonemizer.chunkReport(text)
        val chunks = report.chunks
        if (chunks.isEmpty()) return KittenSynthesis(false, report.skipped)
        val current = session ?: openSession(config) ?: return KittenSynthesis(false, report.skipped)
        if (styles.isEmpty()) styles = library.styles()
        if (styles.isEmpty()) return KittenSynthesis(false, report.skipped)

        val parts = ArrayList<FloatArray>(chunks.size * 2)
        chunks.forEachIndexed { index, chunk ->
            val tokens = KittenTokens.of(chunk, alphabet)
            val style = library.style(voiceKey, tokens.size, styles)
                ?: return KittenSynthesis(false, report.skipped)
            val (waveform, durations) = run(current, tokens, style, speed)
                ?: return KittenSynthesis(false, report.skipped)
            // Only the first chunk keeps its leading pause: later pauses are gaps, not speech onset.
            parts += KittenAudio.chunk(waveform, durations, keepStart = index == 0)
            if (index != chunks.lastIndex) parts += KittenAudio.gap(config.sampleRate)
        }

        val samples = FloatArray(parts.sumOf { it.size })
        var offset = 0
        for (part in parts) {
            part.copyInto(samples, offset)
            offset += part.size
        }
        cacheDir.mkdirs()
        KittenAudio.writeWav(output, samples, config.sampleRate)
        return KittenSynthesis(true, report.skipped)
    }

    private fun openSession(config: KittenModelLibrary.Config): OrtSession? {
        val graph = File(library.directory, config.graph)
        if (!graph.isFile) return null
        return try {
            OrtEnvironment.getEnvironment().createSession(graph.absolutePath).also { session = it }
        } catch (broken: Exception) {
            // Nothing native failed its way into the app: report it and let the fallback speak.
            null
        }
    }

    private fun run(
        session: OrtSession,
        tokens: LongArray,
        style: FloatArray,
        speed: Float,
    ): Pair<FloatArray, LongArray>? {
        val environment = OrtEnvironment.getEnvironment()
        val ids = OnnxTensor.createTensor(environment, LongBuffer.wrap(tokens), longArrayOf(1, tokens.size.toLong()))
        val styleTensor = OnnxTensor.createTensor(environment, FloatBuffer.wrap(style), longArrayOf(1, style.size.toLong()))
        val speedTensor = OnnxTensor.createTensor(environment, FloatBuffer.wrap(floatArrayOf(speed)), longArrayOf(1))
        return try {
            session.run(mapOf("input_ids" to ids, "style" to styleTensor, "speed" to speedTensor)).use { result ->
                val waveform = (result.get(0) as OnnxTensor).floatBuffer.let { buffer ->
                    FloatArray(buffer.remaining()).also { buffer.get(it) }
                }
                val durations = (result.get(1) as OnnxTensor).longBuffer.let { buffer ->
                    LongArray(buffer.remaining()).also { buffer.get(it) }
                }
                if (waveform.isEmpty()) null else waveform to durations
            }
        } catch (broken: Exception) {
            null
        } finally {
            ids.close()
            styleTensor.close()
            speedTensor.close()
        }
    }

    override fun close() {
        session?.close()
        session = null
    }

    private companion object {
        /** The archive's dictionary of spelled words; the front end cannot speak without it. */
        const val LEXICON_FILE = "g2p-cmu_misaki_us.json"
    }

    /** One sentence's outcome: whether a WAV was written, and the words the dictionary could not say. */
    data class KittenSynthesis(val spoken: Boolean, val skipped: List<String>) {
        companion object {
            val Failed = KittenSynthesis(spoken = false, skipped = emptyList())
        }
    }
}

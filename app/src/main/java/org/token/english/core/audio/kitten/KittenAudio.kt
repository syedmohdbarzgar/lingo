package org.token.english.core.audio.kitten

import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The post-processing between the graph and a speaker: the training recipe's trims and fades, and the
 * WAV header the rest of the app already knows how to play.
 *
 * It is pure on purpose. The part of synthesis that cannot be tested without a device is the ONNX
 * session; every rule that decides what the learner actually hears — where a chunk starts, how its
 * end token is cut, the 5 ms fades, 24 kHz mono 16-bit — is arithmetic, and arithmetic can be wrong
 * for months without anyone noticing.
 */
object KittenAudio {

    /** Silence between chunks, as the reference implementation inserts it. */
    const val GAP_SECONDS = 0.15f

    /** The longest fade, in samples (~5 ms at 24 kHz). */
    const val MAX_FADE_SAMPLES = 120

    /**
     * Cuts the padding frames the model emits around a chunk.
     *
     * [keepStart] is true only for the first chunk of an utterance: its leading pause is meaningful
     * speech onset, while every later chunk's is a click. [durations] is the graph's own per-token
     * duration output, in frames, and the samples-per-frame ratio is measured rather than assumed —
     * the graph's hop is not documented anywhere the app can read.
     */
    fun trim(waveform: FloatArray, durations: LongArray, keepStart: Boolean): FloatArray {
        if (waveform.isEmpty() || durations.isEmpty()) return waveform
        val total = durations.sum().coerceAtLeast(1L)
        val samplesPerFrame = max(1, (waveform.size.toDouble() / total.toDouble()).roundToInt())
        val lead = if (keepStart) 0 else max(0L, durations.first() - 1) * samplesPerFrame
        val trail = max(0L, durations.last() - 1) * samplesPerFrame
        val from = lead.toInt().coerceIn(0, waveform.size)
        val to = (waveform.size - trail.toInt()).coerceIn(from, waveform.size)
        return if (lead + trail + samplesPerFrame < waveform.size && to > from) {
            waveform.copyOfRange(from, to)
        } else {
            waveform
        }
    }

    /** The 5 ms fade at both ends, so a chunk never starts or stops on a click. */
    fun fade(waveform: FloatArray, maxFade: Int = MAX_FADE_SAMPLES): FloatArray {
        if (waveform.isEmpty()) return waveform
        val length = min(maxFade, waveform.size / 8)
        if (length <= 0) return waveform
        for (index in 0 until length) {
            val gain = index.toFloat() / length
            waveform[index] *= gain
            waveform[waveform.size - 1 - index] *= gain
        }
        return waveform
    }

    /** Clips to the [-1, 1] range a 16-bit file can hold. */
    fun clip(waveform: FloatArray): FloatArray {
        for (index in waveform.indices) {
            waveform[index] = waveform[index].coerceIn(-1f, 1f)
        }
        return waveform
    }

    /** One chunk, as the learner hears it: trimmed, clipped, faded. */
    fun chunk(waveform: FloatArray, durations: LongArray, keepStart: Boolean): FloatArray =
        fade(clip(trim(waveform, durations, keepStart)))

    /** The silence the reference puts between two chunks of one utterance. */
    fun gap(sampleRate: Int): FloatArray = FloatArray((GAP_SECONDS * sampleRate).roundToInt())

    /** A mono 16-bit PCM WAV file of [samples] (already in [-1, 1]). */
    fun wavBytes(samples: FloatArray, sampleRate: Int): ByteArray {
        val bytes = ByteArrayOutputStream(samples.size * 2 + 44)
        val dataSize = samples.size * 2
        fun le32(value: Int) {
            bytes.write(value and 0xFF)
            bytes.write((value shr 8) and 0xFF)
            bytes.write((value shr 16) and 0xFF)
            bytes.write((value shr 24) and 0xFF)
        }
        fun le16(value: Int) {
            bytes.write(value and 0xFF)
            bytes.write((value shr 8) and 0xFF)
        }
        fun ascii(text: String) = text.forEach { bytes.write(it.code) }

        ascii("RIFF")
        le32(36 + dataSize)
        ascii("WAVE")
        ascii("fmt ")
        le32(16)          // PCM header size
        le16(1)           // PCM, not float or compressed
        le16(1)           // mono
        le32(sampleRate)
        le32(sampleRate * 2)   // byte rate: one channel, two bytes a sample
        le16(2)           // block align
        le16(16)          // bits per sample
        ascii("data")
        le32(dataSize)
        for (sample in samples) {
            val value = (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).roundToInt()
            le16(value and 0xFFFF)
        }
        return bytes.toByteArray()
    }

    fun writeWav(file: File, samples: FloatArray, sampleRate: Int) {
        file.parentFile?.mkdirs()
        file.writeBytes(wavBytes(samples, sampleRate))
    }
}

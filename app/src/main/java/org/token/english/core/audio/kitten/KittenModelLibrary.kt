package org.token.english.core.audio.kitten

import org.json.JSONObject
import java.io.File

/**
 * The files a downloaded Kitten archive put on disk, read as the repository describes itself.
 *
 * Everything here comes from the archive's own `config.json` — which graph to run, what the voice
 * pack is called, what the sample rate is — so a new model upload does not need app code, only a new
 * pinned archive. The names fall back to the ones every published archive uses when a config is
 * missing a field, never to a guess about a file that is not there.
 *
 * Nothing in this class starts a runtime or decodes audio: it answers "what is installed here" so the
 * screens, the plan and the synthesizer can all agree, and it is pure enough to test on the JVM.
 */
class KittenModelLibrary(val directory: File) {

    /** A voice the archive offers: the key names its style matrix in the pack. */
    data class Voice(val key: String, val name: String, val description: String)

    data class Config(
        /** What the model card calls itself, for the screen. */
        val name: String,
        val sampleRate: Int,
        /** The ONNX graph for English, e.g. `kitten_tts_2_pico_en.onnx`. */
        val graph: String,
        val vocabFile: String,
        val voicesFile: String,
        val voices: List<Voice>,
    ) {
        val defaultVoice: Voice? get() = voices.firstOrNull()
    }

    /**
     * The archive's configuration, or null when it is absent or unreadable.
     *
     * A malformed config is not repaired: the model's own file is the contract, and a half-guessed
     * sample rate would produce audio at the wrong speed rather than an honest failure.
     */
    fun config(): Config? {
        val file = File(directory, CONFIG_FILE)
        if (!file.isFile) return null
        val json = try {
            JSONObject(file.readText())
        } catch (broken: Exception) {
            return null
        }
        val english = json.optJSONObject("languages")?.optJSONObject("en")
        val graph = english?.optJSONObject("model_files")?.optString("int8")?.takeIf { it.isNotBlank() }
            ?: english?.optString("model_file")?.takeIf { it.isNotBlank() }
            ?: return null
        val voices = buildList {
            val list = json.optJSONObject("voices")?.optJSONArray("en")
            for (index in 0 until (list?.length() ?: 0)) {
                val voice = list?.optJSONObject(index) ?: continue
                val key = voice.optString("key").takeIf { it.isNotBlank() } ?: continue
                add(
                    Voice(
                        key = key,
                        name = voice.optString("name").ifBlank { key },
                        description = voice.optString("description"),
                    ),
                )
            }
        }
        return Config(
            name = json.optString("name").ifBlank { "Kitten TTS" },
            // 24 kHz is what every published Kitten TTS 2 archive speaks at; the field is in the
            // archive and wins when it is there.
            sampleRate = json.optInt("sample_rate", DEFAULT_SAMPLE_RATE).takeIf { it > 0 } ?: DEFAULT_SAMPLE_RATE,
            graph = graph,
            vocabFile = json.optString("vocab").ifBlank { VOCAB_FILE },
            voicesFile = english?.optString("voices")?.takeIf { it.isNotBlank() } ?: VOICES_FILE,
            voices = voices,
        )
    }

    /** The phoneme alphabet: symbol -> id, exactly the ids the graph was trained with. */
    fun vocab(): Map<String, Int>? = readVocab(File(directory, config()?.vocabFile ?: VOCAB_FILE))

    /** Every voice's style matrix, keyed the way `config.json` names the voices. */
    fun styles(): Map<String, FloatMatrix> {
        val file = config()?.voicesFile ?: VOICES_FILE
        return Npz.read(File(directory, file))
    }

    /**
     * The style row for a chunk of [tokenCount] tokens: the pack holds one row per input length, and a
     * longer chunk uses the last row rather than failing.
     */
    fun style(voiceKey: String?, tokenCount: Int, styles: Map<String, FloatMatrix> = styles()): FloatArray? {
        val matrix = voiceKey?.lowercase()?.let { styles[it] } ?: styles.values.firstOrNull() ?: return null
        if (matrix.rows == 0 || matrix.cols == 0) return null
        return matrix.row(KittenTokens.styleIndex(tokenCount, matrix.rows))
    }

    /**
     * A cheap "is everything here" answer: the files exist, nothing is decompressed.
     *
     * [isComplete] reads the voice pack, which is megabytes; this is what a screen calls on the main
     * thread to decide whether to offer a voice at all.
     */
    val hasFiles: Boolean
        get() {
            val config = config() ?: return false
            if (!File(directory, config.graph).isFile) return false
            if (!File(directory, config.voicesFile).isFile) return false
            return File(directory, config.vocabFile).isFile
        }

    /** True when everything synthesis needs is on disk and readable. */
    val isComplete: Boolean
        get() {
            val config = config() ?: return false
            if (!File(directory, config.graph).isFile) return false
            if (vocab().isNullOrEmpty()) return false
            return styles().isNotEmpty()
        }

    companion object {
        const val CONFIG_FILE = "config.json"
        const val VOCAB_FILE = "vocab.json"
        const val VOICES_FILE = "voices_en.npz"
        const val DEFAULT_SAMPLE_RATE = 24_000

        /** Parses a `vocab.json` document; null when it is not a symbol -> id object. */
        fun readVocab(file: File): Map<String, Int>? {
            if (!file.isFile) return null
            val json = try {
                JSONObject(file.readText())
            } catch (broken: Exception) {
                return null
            }
            val vocab = LinkedHashMap<String, Int>()
            for (key in json.keys()) {
                val id = json.optInt(key, -1)
                if (id >= 0) vocab[key] = id
            }
            return vocab.takeIf { it.isNotEmpty() }
        }
    }
}

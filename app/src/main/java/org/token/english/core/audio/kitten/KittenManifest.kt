package org.token.english.core.audio.kitten

import org.json.JSONException
import org.json.JSONObject

/**
 * One model file, and what it must look like once it lands on the phone.
 *
 * `bytes` and `sha256` come from the datacenter's own `manifest.json`, never from the file that was
 * downloaded: a download the app cannot check is a file the app has to trust, and this app has no
 * HTTP client and no model server to fall back on. Verifying both means a truncated download
 * (a dropped connection on a phone) and a substituted file are both refused before anything tries
 * to read them.
 */
data class KittenFile(
    val name: String,
    val bytes: Long,
    val sha256: String,
)

/**
 * What the datacenter says the voice consists of.
 *
 * The model is **not** in the APK (it is tens of megabytes and changes independently of the app):
 * `KittenVoiceStore` keeps it in the app's internal storage and `KittenVoiceScreen` downloads it
 * through the datacenter's own page. This manifest is the only thing the app trusts, and it is
 * small enough to be served next to that page.
 *
 * [parse] is deliberately strict — every rule below is there because the alternative is a file that
 * either cannot be installed or, worse, is written somewhere it should not be:
 *  - a name with a separator or a leading dot could escape the voice directory (`../…`), so only
 *    `[A-Za-z0-9._-]` is accepted and `..` is refused outright;
 *  - a duplicate name would make "which copy is the model" ambiguous;
 *  - an empty or absurdly large manifest is refused before it is used as a download plan;
 *  - the digest must be 64 lowercase hex characters, so a typo fails the parse instead of failing
 *    every download silently.
 */
data class KittenManifest(
    val version: String,
    val files: List<KittenFile>,
) {
    val totalBytes: Long get() = files.sumOf { it.bytes }

    companion object {
        /** More files than a voice plausibly needs; a bound, not a contract. */
        const val MAX_FILES = 8

        /** One file larger than this is not a phone-sized voice. */
        const val MAX_FILE_BYTES = 256L * 1024 * 1024

        /** And the whole voice must still fit a phone's internal storage. */
        const val MAX_TOTAL_BYTES = 512L * 1024 * 1024

        private val NAME = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$")
        private val DIGEST = Regex("^[0-9a-f]{64}$")

        /** True when [name] is a plain file name this store may create inside its own directory. */
        fun isSafeName(name: String): Boolean = NAME.matches(name) && !name.contains("..")

        /**
         * Reads the manifest the datacenter serves.
         *
         * @throws IllegalArgumentException when the document is not a manifest this app can hold
         *   itself to; the caller shows that as "the voice could not be read", never as a download
         *   that will be retried blindly.
         */
        fun parse(json: String): KittenManifest {
            // A page, a login form or a truncated response is not a manifest: the caller gets one
            // exception type to catch, so "could not read the voice" never differs by JSON error.
            val root = try {
                JSONObject(json)
            } catch (broken: JSONException) {
                throw IllegalArgumentException("the manifest is not JSON: ${broken.message}", broken)
            }
            val version = root.optString("version").trim()
            require(version.isNotEmpty() && version.length <= 64) {
                "the manifest has no usable version"
            }
            val array = root.optJSONArray("files")
            require(array != null && array.length() in 1..MAX_FILES) {
                "the manifest must list between 1 and $MAX_FILES files"
            }

            val files = (0 until array.length()).map { index ->
                val entry = array.getJSONObject(index)
                val name = entry.optString("name").trim()
                require(isSafeName(name)) { "the manifest lists an unusable file name: '$name'" }
                val bytes = entry.optLong("bytes", -1L)
                require(bytes in 1..MAX_FILE_BYTES) { "the manifest lists a bad size for $name" }
                val digest = entry.optString("sha256").trim()
                require(DIGEST.matches(digest)) { "the manifest lists a bad digest for $name" }
                KittenFile(name = name, bytes = bytes, sha256 = digest)
            }
            require(files.map { it.name }.toSet().size == files.size) {
                "the manifest lists the same file twice"
            }
            val total = files.sumOf { it.bytes }
            require(total <= MAX_TOTAL_BYTES) { "the manifest is larger than a voice may be" }

            return KittenManifest(version = version, files = files)
        }
    }
}

package org.token.english.core.audio.kitten

import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/** One file's progress, reported while bytes are being written. */
data class KittenTransfer(val file: String, val bytes: Long, val total: Long)

/**
 * What the app knows about the Kitten voice on this device, read from the files themselves.
 *
 * The state is never stored beside them: a boolean in DataStore would say "installed" after a
 * backup restored half a model, and the next take would fail inside the engine instead of falling
 * back to the device's own voice. [KittenVoiceStore.state] re-reads what is on disk.
 */
sealed interface KittenInstall {

    /** Nothing, or nothing that matches the manifest: the device voice is the only one. */
    data object Absent : KittenInstall

    /** Some files are there and wrong or missing — a download that stopped halfway. */
    data class Partial(val present: Int, val expected: Int) : KittenInstall

    /** Every file matches its size and digest. */
    data class Installed(val version: String, val bytes: Long) : KittenInstall
}

/**
 * The Kitten voice lives in the app's **internal** storage, and only there.
 *
 * Internal storage is the requirement, not a preference: `filesDir` is the one place no other app
 * can write to (a model in shared storage could be swapped for another by anything with access),
 * it is excluded from the learner's own file browsing, and `noBackupFilesDir` is avoided on purpose
 * — a multi-megabyte model is not something Auto Backup should try to carry (the Vosk model already
 * taught that lesson: it exceeded the 25 MB cap and cancelled the whole backup).
 *
 * The store does no network I/O. It knows how to name a temporary file, verify a download against
 * the manifest and put it in place; who fetches the bytes is the caller's business.
 */
class KittenVoiceStore(rootDir: File) {

    /** `filesDir/voices/kitten` — internal, app-private, and per-voice. */
    val directory: File = File(File(rootDir, "voices"), "kitten")

    /** The temporary file a download writes into before it is checked. */
    fun temporaryFor(name: String): File {
        require(KittenManifest.isSafeName(name)) { "unusable file name: $name" }
        return File(directory, "$name.part")
    }

    /** The final path of a manifest file. */
    fun destinationOf(file: KittenFile): File {
        require(KittenManifest.isSafeName(file.name)) { "unusable file name: ${file.name}" }
        return File(directory, file.name)
    }

    /**
     * Writes [source] into the temporary file, then installs it if it verifies.
     *
     * This is the **only** way bytes become a voice, whichever way they arrived: an http download
     * (`KittenFetcher`) or a file the learner already has on the phone (a model copied across once so
     * it is not downloaded twice, or never at all on a metered connection) go through the same size
     * bound, the same digest check and the same rename. A source that sends more than the manifest
     * promised is stopped at that size instead of filling the phone.
     *
     * @return true when the file is in place and matches the manifest.
     */
    fun install(
        file: KittenFile,
        source: InputStream,
        onProgress: (KittenTransfer) -> Unit = {},
    ): Boolean {
        val part = temporaryFor(file.name)
        part.parentFile?.mkdirs()
        try {
            part.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var written = 0L
                while (true) {
                    val read = source.read(buffer)
                    if (read <= 0) break
                    written += read
                    if (written > file.bytes) {
                        part.delete()
                        return false
                    }
                    output.write(buffer, 0, read)
                    onProgress(KittenTransfer(file.name, written, file.bytes))
                }
            }
        } catch (broken: IOException) {
            part.delete()
            return false
        }
        return commit(part, file)
    }

    /** Throws away a temporary file a failed attempt left behind. */
    fun discard(file: KittenFile) {
        temporaryFor(file.name).delete()
    }

    /**
     * Checks a finished download and moves it into place.
     *
     * Both the size and the digest are checked **before** the rename, so a half-download can never
     * be mistaken for the model: a wrong file is deleted and reported, and the previous install (if
     * any) is left untouched.
     *
     * @return true when the file is in place.
     */
    fun commit(temporary: File, file: KittenFile): Boolean {
        if (!temporary.isFile || temporary.length() != file.bytes) {
            temporary.delete()
            return false
        }
        if (sha256(temporary) != file.sha256) {
            temporary.delete()
            return false
        }
        val destination = destinationOf(file)
        destination.parentFile?.mkdirs()
        // A stale copy from an older version goes only once the new one is known good.
        if (destination.exists()) destination.delete()
        return temporary.renameTo(destination)
    }

    /**
     * Downloads a model that travels as one archive, then unpacks it.
     *
     * The bytes are streamed into the `.part` file first, exactly like a loose file, and only a
     * complete `part` is handed to [installArchive] — so a dropped connection leaves no half-archive
     * and the previous install untouched. The archive itself is **not** what the app keeps: it is
     * verified, unpacked and deleted, because a zip in the voice directory is a file nothing can read.
     *
     * @return true when the model is unpacked and verified.
     */
    fun installArchive(
        file: KittenFile,
        source: InputStream,
        onProgress: (KittenTransfer) -> Unit = {},
    ): Boolean {
        val part = temporaryFor(file.name)
        part.parentFile?.mkdirs()
        try {
            part.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var written = 0L
                while (true) {
                    val read = source.read(buffer)
                    if (read <= 0) break
                    written += read
                    if (written > file.bytes) {
                        part.delete()
                        return false
                    }
                    output.write(buffer, 0, read)
                    onProgress(KittenTransfer(file.name, written, file.bytes))
                }
            }
        } catch (broken: IOException) {
            part.delete()
            return false
        }
        return installArchive(file, part)
    }

    /**
     * Installs a model that travels as one archive: verify the archive, unpack, move in.
     *
     * The owner's rule is a single `.zip` per engine (one download, one digest), which is why this
     * is a second entry point rather than a third file type in [install]. The order matters:
     * the archive is checked by size **and** digest before anything is unpacked, unpacking happens
     * in a staging directory so a refused or broken archive cannot leave half a model in place, and
     * only then are the files moved into the voice directory and the digest recorded as a marker.
     *
     * @return true when the model is installed; a refusal leaves the previous install untouched.
     */
    fun installArchive(file: KittenFile, archive: File): Boolean {
        if (!archive.isFile || archive.length() != file.bytes || sha256(archive) != file.sha256) {
            archive.delete()
            return false
        }
        val staging = File(directory, "${ARCHIVE_MARKER}.staging")
        staging.deleteRecursively()
        val names = KittenArchive.extract(archive, staging, KittenManifest.MAX_TOTAL_BYTES)
        if (names == null) {
            staging.deleteRecursively()
            archive.delete()
            return false
        }
        if (!directory.isDirectory && !directory.mkdirs()) {
            staging.deleteRecursively()
            return false
        }
        // A new model replaces the old one completely. Deleting only the names it happens to carry
        // would leave a file the previous version had — stale weights the engine could load next to
        // the new ones — and `state` would report an install that no manifest describes.
        directory.listFiles()
            ?.filter { it.name != staging.name }
            ?.forEach { it.deleteRecursively() }

        var moved = 0
        for (name in names) {
            val source = File(staging, name)
            val destination = File(directory, name)
            if (destination.exists()) destination.delete()
            if (source.renameTo(destination)) moved++
        }
        staging.deleteRecursively()
        if (moved != names.size) {
            directory.listFiles()?.forEach { it.delete() }
            return false
        }
        // The marker is what `state` reads: an archive has no single file left to measure. The
        // archive itself is deleted on every path above, so nothing here can leave a `.zip` behind.
        File(directory, ARCHIVE_MARKER).writeText(file.sha256)
        archive.delete()
        return true
    }

    /** Everything the app needs to know, measured on disk rather than remembered. */
    fun state(manifest: KittenManifest): KittenInstall {
        val archive = manifest.files.firstOrNull { KittenArchive.isArchive(it.name) }
        if (archive != null) {
            val marker = File(directory, ARCHIVE_MARKER)
            return if (marker.isFile && marker.readText().trim() == archive.sha256) {
                KittenInstall.Installed(manifest.version, manifest.totalBytes)
            } else {
                KittenInstall.Absent
            }
        }
        var present = 0
        var complete = 0
        for (file in manifest.files) {
            val destination = destinationOf(file)
            if (!destination.isFile) continue
            present++
            if (destination.length() == file.bytes && sha256(destination) == file.sha256) complete++
        }
        return when {
            complete == manifest.files.size -> KittenInstall.Installed(manifest.version, manifest.totalBytes)
            present == 0 -> KittenInstall.Absent
            else -> KittenInstall.Partial(present, manifest.files.size)
        }
    }

    /**
     * The digest of the archive this voice was installed from, or null when nothing is installed.
     *
     * An unpacked model has no single file left to measure, so the marker is the only record of which
     * variant is on disk. Without it a screen can say «مدلی هست» but not *which*, and selecting the
     * other variant then reports «مدلی روی گوشی نیست» while 15 MB sits in the folder.
     */
    fun installedArchive(): String? {
        val marker = File(directory, ARCHIVE_MARKER)
        if (!marker.isFile) return null
        return marker.readText().trim().takeIf { it.isNotEmpty() }
    }

    /**
     * What the voice occupies on this phone, in bytes — 0 when nothing is stored.
     *
     * Counted from the files, not from the manifest: a partial download, a `.part` file or a model
     * installed from an older identity all take space, and a screen that reported the manifest's total
     * would tell a learner their storage is free while 30 MB sits in it.
     */
    fun totalBytes(): Long =
        if (!directory.isDirectory) 0L else directory.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }

    /** Removes the voice and any half-downloaded file. The device voice is unaffected. */
    fun clear() {
        directory.listFiles()?.forEach { it.delete() }
        directory.delete()
    }

    companion object {
        /** The marker naming the archive digest an install came from. */
        const val ARCHIVE_MARKER = ".archive-sha256"

        /** Lowercase hex SHA-256 of a file, streamed so a 40 MB model is not read into memory. */
        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

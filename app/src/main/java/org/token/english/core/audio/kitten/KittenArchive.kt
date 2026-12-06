package org.token.english.core.audio.kitten

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream

/**
 * A model shipped as one `.zip`, unpacked safely.
 *
 * The owner's rule is that each engine's files travel as a single archive: one download, one digest,
 * one thing to replace when the model changes. An archive is also the one download format that can
 * write **many** files, so it is the one that can write outside the voice directory — a zip entry
 * named `../../databases/progress.db` is a real attack on an app that extracts blindly. Nothing here
 * ever trusts an entry name:
 *
 *  - the name must pass [KittenManifest.isSafeName], which refuses separators, a leading dot and
 *    `..`, so an entry can only ever be a plain file **inside** the target directory;
 *  - directory entries are skipped rather than created;
 *  - entries are bounded in number and in total bytes, so a zip bomb is a refusal, not a full disk;
 *  - a refusal deletes what the attempt already wrote.
 *
 * Pure JDK (`java.util.zip`), so `KittenArchiveTest` can build a real archive and read it back on the
 * host. Extracting into a staging directory and moving the files in is [KittenVoiceStore]'s job.
 */
object KittenArchive {

    /** More files than a voice plausibly needs; a bound, not a contract. */
    const val MAX_ENTRIES = 32

    /** The archive's own name says it is one; anything else is a loose file in the manifest. */
    fun isArchive(name: String): Boolean = name.endsWith(".zip", ignoreCase = true)

    /**
     * Extracts every entry of [archive] into [into].
     *
     * @param maxBytes the total uncompressed budget; the caller passes the manifest's ceiling.
     * @return the extracted names in archive order, or null when the archive was refused or broken.
     */
    fun extract(archive: File, into: File, maxBytes: Long): List<String>? {
        val written = mutableListOf<String>()
        var total = 0L
        var entries = 0
        try {
            ZipInputStream(BufferedInputStream(FileInputStream(archive))).use { zip ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) {
                        zip.closeEntry()
                        continue
                    }
                    if (++entries > MAX_ENTRIES || !KittenManifest.isSafeName(entry.name)) {
                        discard(written, into)
                        return null
                    }
                    if (!into.isDirectory && !into.mkdirs()) {
                        discard(written, into)
                        return null
                    }
                    val target = File(into, entry.name)
                    FileOutputStream(target).use { output ->
                        while (true) {
                            val read = zip.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > maxBytes) {
                                output.close()
                                target.delete()
                                discard(written, into)
                                return null
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                    written += entry.name
                    zip.closeEntry()
                }
            }
        } catch (broken: IOException) {
            discard(written, into)
            return null
        }
        // An empty archive is not a model: it would install "nothing" and report success.
        return written.ifEmpty { null }
    }

    private fun discard(written: List<String>, into: File) {
        written.forEach { name -> File(into, name).delete() }
    }
}

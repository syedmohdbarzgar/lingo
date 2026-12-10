package org.token.english

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The backup contract, as a test instead of three comments (`v15 §I-9`, after the restore-start pass).
 *
 * `backup_rules.xml` and `data_extraction_rules.xml` are the only place that decides what a learner's
 * progress survives. Both have already caused a real loss once: the extracted Vosk model (~67 MB)
 * pushed Auto Backup past its 25 MB cap, which **silently cancels the whole backup** — the learner's
 * database went with it. The `datastore/` exclusion is the same kind of decision from the other
 * direction: loose it and a restore replays a subscription the phone never bought.
 *
 * Neither file is read by any test, and neither is exercised by the JVM suite, so until this class a
 * one-line edit could undo either rule with nothing going red. It reads the files as text (like
 * `DocCodeConsistencyTest` reads the docs) because the contract *is* the XML: a rule that is written
 * but not referenced from the manifest backs up nothing, and both halves are asserted here.
 *
 * What this cannot prove is that the platform obeys the rules — that needs a real Auto Backup restore
 * on a phone (`docs/testing.md`).
 */
class BackupContractTest {

    @Test
    fun `the learner's progress is not excluded from backup`() {
        // The whole point of the rules is that english.db travels. An exclude for the database domain
        // (or the file itself, or a catch-all) would satisfy "no model in the backup" by throwing away
        // the progress it was supposed to protect.
        listOf(backupRules() to "backup_rules.xml", extractionRules() to "data_extraction_rules.xml")
            .forEach { (xml, name) ->
                excludes(xml).forEach { rule ->
                    assertTrue(
                        "$name excludes '${rule.path}' — learner progress must stay restorable",
                        rule.path !in PROGRESS_PATHS,
                    )
                    assertTrue(
                        "$name excludes a catch-all '${rule.path}' (domain ${rule.domain})",
                        rule.path.isNotBlank() && rule.path !in CATCH_ALL_PATHS,
                    )
                }
            }
    }

    @Test
    fun `the entitlement mirror travels nowhere`() {
        // Restoring the subscription mirror would be a purchase that never happened on this phone.
        assertTrue(
            "backup_rules.xml must exclude datastore/",
            Rule("file", "datastore/") in excludes(backupRules()),
        )
        assertTrue(
            "cloud backup must exclude datastore/",
            Rule("file", "datastore/") in excludes(section(extractionRules(), "cloud-backup")),
        )
        assertTrue(
            "device-to-device transfer must exclude datastore/",
            Rule("file", "datastore/") in excludes(section(extractionRules(), "device-transfer")),
        )
    }

    @Test
    fun `the two model folders stay out of the backup on every path`() {
        // Both are copies of something the app can re-obtain, both are 15–67 MB, and either one alone
        // crosses the 25 MB cap that silently cancels the backup this app depends on.
        val contexts = listOf(
            "backup_rules.xml" to backupRules(),
            "data_extraction_rules cloud-backup" to section(extractionRules(), "cloud-backup"),
            "data_extraction_rules device-transfer" to section(extractionRules(), "device-transfer"),
        )
        contexts.forEach { (name, xml) ->
            assertTrue(
                "$name must exclude the extracted Vosk model (vosk/)",
                Rule("file", "vosk/") in excludes(xml),
            )
            assertTrue(
                "$name must exclude the downloaded voice (voices/)",
                Rule("file", "voices/") in excludes(xml),
            )
        }
    }

    @Test
    fun `the manifest points at both rule files and backup stays on`() {
        val manifest = read("app/src/main/AndroidManifest.xml")
        assertTrue(
            "allowBackup=\"true\" is what makes progress restorable at all",
            manifest.contains("android:allowBackup=\"true\""),
        )
        assertTrue(
            "the application element must reference data_extraction_rules (API 31+)",
            manifest.contains("android:dataExtractionRules=\"@xml/data_extraction_rules\""),
        )
        assertTrue(
            "the application element must reference backup_rules (API ≤ 30)",
            manifest.contains("android:fullBackupContent=\"@xml/backup_rules\""),
        )
    }

    @Test
    fun `the excluded set is exactly the three folders this app decided on`() {
        // A new exclusion has to be a conscious decision, not a diff nobody read: if it is genuinely
        // right, this list grows in the same commit that adds the reason (and the doc entry).
        assertEquals(
            "backup_rules.xml exclusions changed — say why in docs/debt.md and update this list",
            setOf(
                Rule("file", "datastore/"),
                Rule("file", "vosk/"),
                Rule("file", "voices/"),
            ),
            excludes(backupRules()).toSet(),
        )
        listOf("cloud-backup", "device-transfer").forEach { tag ->
            assertEquals(
                "data_extraction_rules.xml <$tag> exclusions changed — see docs/debt.md",
                setOf(
                    Rule("file", "datastore/"),
                    Rule("file", "vosk/"),
                    Rule("file", "voices/"),
                ),
                excludes(section(extractionRules(), tag)).toSet(),
            )
        }
    }

    // ------------------------------------------------------------------ plumbing

    private data class Rule(val domain: String, val path: String)

    private fun backupRules(): String = read("app/src/main/res/xml/backup_rules.xml")

    private fun extractionRules(): String = read("app/src/main/res/xml/data_extraction_rules.xml")

    /** The contents of one `<tag>…</tag>` block — the two halves of the API 31+ file. */
    private fun section(xml: String, tag: String): String =
        Regex("<$tag>(.*?)</$tag>", RegexOption.DOT_MATCHES_ALL).find(xml)
            ?.groupValues?.get(1)
            ?: error("data_extraction_rules.xml has no <$tag> block — the gate cannot check it")

    /** Every `<exclude domain="…" path="…" />` in a file, attribute order agnostic. */
    private fun excludes(xml: String): List<Rule> =
        Regex("""<exclude\s+([^>]*?)/>""").findAll(xml).map { match ->
            val attributes = match.groupValues[1]
            Rule(
                domain = attribute(attributes, "domain"),
                path = attribute(attributes, "path"),
            )
        }.toList()

    private fun attribute(attributes: String, name: String): String =
        Regex("""$name\s*=\s*"([^"]*)"""").find(attributes)?.groupValues?.get(1)
            ?: error("<exclude> without a $name attribute: $attributes")

    /**
     * Reads a repo file from either working directory the suite can be started in (`app/` from the
     * module, or the repo root from `check`) — the same two-candidate rule `DocCodeConsistencyTest`
     * uses, so this class cannot quietly skip its check by not finding the file.
     */
    private fun read(path: String): String {
        val candidates = listOf(File("../$path"), File(path))
        return candidates.firstOrNull { it.isFile }?.readText()
            ?: error("$path not found from ${File(".").absolutePath} — the backup gate would be blind")
    }

    private companion object {
        /** Paths that would take the learner's own progress out of the backup. */
        val PROGRESS_PATHS = setOf("databases", "databases/", "english.db", "databases/english.db")

        /** A path that excludes everything, which would hide the damage behind a green test. */
        val CATCH_ALL_PATHS = setOf(".", "", "/", "*")
    }
}

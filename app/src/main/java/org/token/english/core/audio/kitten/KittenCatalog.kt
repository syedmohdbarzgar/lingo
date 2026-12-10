package org.token.english.core.audio.kitten

/**
 * Where the Kitten voice lives — **the one place to change it when the host moves.**
 *
 * The model is deliberately not in the APK: the archives are 15–30 MB, and none of that should be
 * paid for by a learner who never turns the voice on. Both hosted archives are the
 * `KittenML/kitten-tts-2-*` models. Their **weights** are under the **Stellon Labs Community Licence**,
 * not the Apache-2.0 licence of KittenML's code: research and non-commercial use are free, commercial
 * use needs registration with Stellon Labs and ends past $1M of revenue or funding, and §IV(a) makes
 * attribution a condition of distributing the weights or a product built on them. Shipping them in a
 * subscription app is therefore the owner's licensing decision, not a code one — and this repo's own
 * licence is still unchosen (README). What the code may assume is only what `docs/debt.md` records, so
 * serving them from the owner's
 * drive is allowed; each archive carries the model's own `README.md` for attribution.
 *
 * Every entry is a **share page**, not a file: the learner opens it, taps through the host's own
 * steps, and the browser's last request is the archive. That last URL is what `DownloadListener`
 * hands the app, and it is never shown or chosen by the app.
 *
 * The host serves no `manifest.json`, so each variant carries its identity **pinned in the build**
 * ([KittenCatalog.Download.manifest]) — the same name/bytes/SHA-256 triple a fetched manifest would
 * give. A download that does not match is refused, and a new model needs an app release rather than a
 * manifest edit: that is the honest price of one file on a drive instead of a datacenter.
 */
object KittenCatalog {

    /**
     * One downloadable voice variant: the page a learner opens, and what the file it produces must be.
     *
     * Pico and Nano are the same engine with different weights — Nano is roughly twice the size and
     * the better voice — so both are offered and the learner picks. Installing one replaces the other
     * (`KittenVoiceStore.installArchive` clears the directory first), and the two identities differ,
     * so the screen can always say which one is on disk.
     */
    data class Download(
        /** Shown as the chooser's label. */
        val label: String,
        /** The share page, over https. */
        val pageUrl: String,
        /** Exactly what the archive behind that page must be. */
        val manifest: KittenManifest,
    )

    /**
     * A manifest URL, when the host can serve one.
     *
     * Empty on purpose: keep it empty while the identities above are pinned, and fill it only when
     * there is a real document to fetch — the screen prefers it over the pinned values.
     */
    const val MANIFEST_URL: String = ""

    val DOWNLOADS: List<Download> = listOf(
        Download(
            label = "Pico — سبک‌ترین (۱۵ مگابایت)",
            pageUrl = "https://my.files.ir/drive/s/LIpnlWM2Z2OoayahE8SCJw02JNxdZk",
            manifest = KittenManifest(
                version = "kitten-tts-2-pico-2026-12-06",
                files = listOf(
                    KittenFile(
                        name = "kitten-tts-2-pico.zip",
                        // `models/manifest.kitten-tts-2-pico.json`, built by scripts/zip_tts_models.py
                        bytes = 15_864_796L,
                        sha256 = "bfd86c5613fed4c8062dcd78f2793a5c674c827115f38c2764567a344a7eb5da",
                    ),
                ),
            ),
        ),
        Download(
            label = "Nano — صدای بهتر (۳۰ مگابایت)",
            pageUrl = "https://my.files.ir/drive/s/D9QgVEK78YLS2R6Vu3JWe2fm5JJVBq",
            manifest = KittenManifest(
                version = "kitten-tts-2-nano-2026-12-06",
                files = listOf(
                    KittenFile(
                        name = "kitten-tts-2-nano.zip",
                        // `models/manifest.kitten-tts-2-nano.json`
                        bytes = 31_141_905L,
                        sha256 = "e36a2b01e8ed708097a6b55b036f262b5218753006318c52ded5ec2379f71911",
                    ),
                ),
            ),
        ),
    )

    /**
     * Whether the app can **speak** with a downloaded model.
     *
     * True since the inference pass: `OnnxKittenVoice` runs the archive's graph on ONNX Runtime, with
     * the text front end (`KittenPhonemizer`) and the training recipe (`KittenTokens`, `KittenAudio`)
     * above it. The engine is only *usable* when a model is also installed, which is the plan's
     * question (`TtsEnginePlan.of(facts, kittenInstalled)`), not this flag's.
     */
    const val ENGINE_AVAILABLE: Boolean = true

    /**
     * The variant a marker digest belongs to, or null when the digest names none of them.
     *
     * The marker is the archive's digest (`KittenVoiceStore.installedArchive`), and an archive's
     * digest is exactly how a variant is identified here — so this is the one honest answer to «کدام
     * نسخه روی گوشی است؟». A null is not an error: a model installed from an older build, or a drive
     * that was re-packaged, leaves a digest these entries do not describe, and the screen says so
     * rather than guessing a name.
     */
    fun variantFor(
        installedArchive: String?,
        downloads: List<Download> = DOWNLOADS,
    ): Download? {
        if (installedArchive.isNullOrBlank()) return null
        return downloads.firstOrNull { download ->
            download.manifest.files.any { it.sha256 == installedArchive }
        }
    }

    /** True when every variant has a page and an identity the download can be held to. */
    val isConfigured: Boolean
        get() = DOWNLOADS.isNotEmpty() &&
            DOWNLOADS.all { download ->
                download.pageUrl.startsWith("https://") &&
                    (download.manifest.files.isNotEmpty() || MANIFEST_URL.startsWith("https://"))
            }

    /**
     * Whether Settings should present the voice as a *voice*: a page to download from **and** an
     * engine to speak with. Both halves are required, so the entry cannot reappear through either.
     *
     * The row is only *usable* when a model is installed as well: that is the plan's question, not
     * this one (`TtsEnginePlan.of(facts, kittenInstalled)`).
     */
    val isReady: Boolean get() = isConfigured && ENGINE_AVAILABLE

}


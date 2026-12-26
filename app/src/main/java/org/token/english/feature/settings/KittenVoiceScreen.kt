package org.token.english.feature.settings

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.token.english.core.audio.kitten.KittenCatalog
import org.token.english.core.audio.kitten.KittenFetcher
import org.token.english.core.audio.kitten.KittenDownloadHost
import org.token.english.core.audio.kitten.KittenInstall
import org.token.english.core.audio.kitten.KittenManifest
import org.token.english.core.audio.kitten.KittenTransfer
import org.token.english.core.audio.kitten.KittenVoiceStore
import org.token.english.core.common.bidiNumber
import org.token.english.core.designsystem.AppSpacing
import org.token.english.core.designsystem.component.AppCard
import org.token.english.core.designsystem.component.AppChip
import org.token.english.core.designsystem.component.InfoBanner
import org.token.english.core.designsystem.component.SecondaryButton
import org.token.english.core.designsystem.component.SectionHeader

/**
 * The Kitten voice's download screen: the datacenter's own page in a `WebView`, and the files it
 * hands over written into the app's **internal** storage.
 *
 * Why a WebView rather than a plain link: the voice is not served as one direct URL. The page has
 * its own steps (choose the variant, accept the licence, start the download), and only the last of
 * those produces a file URL — which is what `DownloadListener` receives. Everything after that is
 * the app's job and stays the app's job:
 *
 *  - the bytes go to `filesDir/voices/kitten/<name>.part` (see `KittenVoiceStore`), never to shared
 *    storage or the cache, and never through Android's `DownloadManager` (which would write to a
 *    public directory where any app with storage access could swap the model);
 *  - a finished file is installed only when its size **and** SHA-256 match the datacenter's
 *    manifest, so a dropped connection cannot leave a model that half-loads;
 *  - a failure deletes the partial file, and the previous voice — if any — is untouched.
 *
 * The screen claims only what it did: the model was stored, verified and unpacked. Whether the app
 * speaks with it is the learner's choice in Settings, and until a model is there the app keeps
 * speaking through the device's own engine.
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun KittenVoiceScreen(
    store: KittenVoiceStore,
    fetcher: KittenFetcher,
    onBack: () -> Unit,
    downloads: List<KittenCatalog.Download> = KittenCatalog.DOWNLOADS,
    manifestUrl: String = KittenCatalog.MANIFEST_URL,
) {
    val scope = rememberCoroutineScope()
    // Which variant this visit is about. Both live on the same host and land in the same directory,
    // so the choice is only "which identity do I hold this download to".
    // `mutableIntStateOf`: an index is a primitive, and boxing it is the one warning lint would make
    // us budget for a choice (AutoboxingStateCreation).
    var selectedVariant by remember { mutableIntStateOf(0) }
    val variant = downloads.getOrNull(selectedVariant) ?: downloads.first()
    var manifest by remember { mutableStateOf<KittenManifest?>(null) }
    var install by remember { mutableStateOf<KittenInstall>(KittenInstall.Absent) }
    var progress by remember { mutableStateOf<KittenTransfer?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }
    // The page is a third-party drive with its own buttons: opening it only on request keeps the
    // screen's own steps readable above it.
    var showPage by remember { mutableStateOf(false) }
    // A page that cannot be loaded used to leave a blank white box: the WebView has no error text of
    // its own, and silence on a screen the learner opened on purpose reads as a broken app.
    var pageError by remember { mutableStateOf<String?>(null) }
    var reloadTick by remember { mutableIntStateOf(0) }
    // Removing a model is one tap away from losing a 15–30 MB download; it asks first.
    var confirmDelete by remember { mutableStateOf(false) }
    // What the voice actually occupies, re-read with the rest of the disk state.
    var storedBytes by remember { mutableLongStateOf(0L) }
    // Which variant is on disk — a model that is here is not necessarily the one this visit is about.
    var installedVariant by remember { mutableStateOf<KittenCatalog.Download?>(null) }

    /**
     * The identity the download is held to.
     *
     * A manifest URL wins when the owner hosts one; otherwise the build's pinned identity is used,
     * because this drive link serves the archive and nothing else. Both answer the same question —
     * "what exactly is this model" — and neither trusts the bytes that arrive.
     */
    fun knownManifest(): KittenManifest? =
        if (manifestUrl.isBlank()) variant.manifest else fetcher.manifest(manifestUrl)

    // The truth is on disk, not in this composable: a return from the screen, a failed download or
    // a cleared voice all re-read it.
    fun refresh() {
        scope.launch {
            install = withContext(Dispatchers.IO) {
                val known = manifest ?: knownManifest().also { manifest = it }
                if (known == null) KittenInstall.Absent else store.state(known)
            }
            storedBytes = withContext(Dispatchers.IO) { store.totalBytes() }
            installedVariant = withContext(Dispatchers.IO) {
                KittenCatalog.variantFor(store.installedArchive(), downloads)
            }
        }
    }

    fun installFrom(url: String, suggestedName: String?) {
        if (downloading) return
        // A share page can end in a `blob:` or `data:` URL, which only the page's own JavaScript
        // can read. Saying that plainly beats a generic failure the learner cannot act on.
        if (!url.startsWith("https://")) {
            message = "این صفحه فایل را با روشی تحویل داد که برنامه نمی‌تواند خودش ذخیره کند. " +
                "دکمهٔ دانلود صفحه را طوری بزن که دانلود معمولی مرورگر شروع شود."
            return
        }
        downloading = true
        message = null
        scope.launch {
            val known = manifest ?: withContext(Dispatchers.IO) { knownManifest() }
                .also { manifest = it }
            if (known == null) {
                downloading = false
                message = "فهرست فایل‌های مدل خوانده نشد. اینترنت را بررسی کن و دوباره تلاش کن."
                return@launch
            }
            val file = known.files.firstOrNull { it.name == suggestedName }
                ?: known.files.singleOrNull()
            if (file == null) {
                downloading = false
                message = "این فایل در فهرست مدل نیست، پس ذخیره نشد (${suggestedName ?: "نام نامشخص"})."
                return@launch
            }
            val ok = withContext(Dispatchers.IO) {
                fetcher.download(url, file) { progress = it }
            }
            progress = null
            downloading = false
            message = if (ok) {
                "مدل ذخیره و بررسی شد. حالا می‌توانی از «تنظیمات ← صدا و گفتار» انتخابش کنی."
            } else {
                "دانلود کامل نشد یا فایل با فهرست نمی‌خواند؛ چیزی ذخیره نشد."
            }
            install = withContext(Dispatchers.IO) { store.state(known) }
            storedBytes = withContext(Dispatchers.IO) { store.totalBytes() }
            installedVariant = withContext(Dispatchers.IO) {
                KittenCatalog.variantFor(store.installedArchive(), downloads)
            }
        }
    }

    // On open, not only on «بررسی دوباره»: `install` starts at `Absent`, so a screen that never ran
    // this read told a learner with a stored model that no model was on the phone.
    LaunchedEffect(Unit) { refresh() }

    var webView by remember { mutableStateOf<WebView?>(null) }
    // «تلاش دوباره» after a failed load: reload what the view has, once per tap.
    LaunchedEffect(reloadTick) {
        if (reloadTick > 0) webView?.reload()
    }
    DisposableEffect(Unit) {
        onDispose {
            webView?.stopLoading()
            webView?.destroy()
            webView = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("صدای Kitten", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            AppCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    SectionHeader("وضعیت صدا")
                    Text(
                        text = when (val current = install) {
                            is KittenInstall.Installed ->
                                "مدل روی گوشی ذخیره شده: ${current.version} — " +
                                    "${bidiNumber((current.bytes / (1024 * 1024)).toInt())} مگابایت" +
                                    (installedVariant?.let { " (${it.label})" } ?: "")
                            is KittenInstall.Partial ->
                                "نصب ناقص است: ${bidiNumber(current.present)} از " +
                                    "${bidiNumber(current.expected)} فایل. دانلود را از نو شروع کن."
                            // The other variant answers a different question than this one: a model is
                            // here, it is just not the one the chips have selected. Saying nothing told
                            // the learner their download had vanished.
                            KittenInstall.Absent -> {
                                val other = installedVariant?.takeIf { it != variant }
                                if (other != null) {
                                    "نسخهٔ دیگری روی گوشی است: ${other.label}. اگر این نسخه را دانلود " +
                                        "کنی، جای آن را می‌گیرد و نسخهٔ قبلی پاک می‌شود."
                                } else {
                                    "مدلی روی گوشی نیست؛ صدا از موتور گفتار دستگاه پخش می‌شود."
                                }
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    // The one sentence this screen owed the learner: a stored model is not a voice.
                    // Saying it only when nothing is stored let «نصب است» read as «آماده است».
                    Text(
                        text = if (install is KittenInstall.Installed) {
                            "مدل ذخیره شده و آماده است: در «تنظیمات ← صدا و گفتار» می‌توانی همین صدا را " +
                                "انتخاب کنی تا درس‌ها با آن خوانده شوند."
                        } else {
                            "بعد از ذخیرهٔ مدل، در «تنظیمات ← صدا و گفتار» می‌توانی این صدا را انتخاب کنی."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // Reported while it happens: a voice is tens of megabytes, and a screen that
                    // says nothing for that long reads as a broken button.
                    if (storedBytes > 0L) {
                        // The number the learner needs to decide whether to keep the voice: a model is
                        // tens of megabytes on a phone that may not have them to spare.
                        Text(
                            text = "فضای گرفته‌شده روی گوشی: ${megabytes(storedBytes)} مگابایت",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    progress?.let { current ->
                        LinearProgressIndicator(
                            progress = {
                                if (current.total <= 0L) 0f
                                else (current.bytes.toFloat() / current.total).coerceIn(0f, 1f)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = "${current.file}: ${bidiNumber((current.bytes / 1024).toInt())} از " +
                                "${bidiNumber((current.total / 1024).toInt())} کیلوبایت",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    message?.let { InfoBanner(message = it) }
                    SecondaryButton(
                        text = "بررسی دوباره",
                        onClick = { refresh() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (install != KittenInstall.Absent) {
                        SecondaryButton(
                            text = "حذف مدل",
                            onClick = { confirmDelete = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (!KittenCatalog.isConfigured) {
                // No invented host: the owner points the app at the page before this screen means
                // anything, and until then it says so rather than loading a dead URL.
                Text(
                    text = "آدرس صفحهٔ دانلود در برنامه تنظیم نشده است (KittenCatalog). " +
                        "تا آن زمان مدلی دانلود نمی‌شود و صدا از موتور دستگاه پخش می‌شود.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                // Three numbered steps instead of a bare browser: the host's own page has its own
                // buttons, and a learner dropped into it with no idea what to press is the confusion
                // this list removes. The page opens only when the learner asks for it.
                Text(
                    text = "۱) نسخه را انتخاب کن.  ۲) «باز کردن صفحهٔ دانلود» را بزن.  ۳) در آن صفحه " +
                        "دکمهٔ دانلود فایل را بزن؛ خودِ برنامه دانلود را می‌گیرد و بررسی می‌کند.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                // Which weights: same engine, different quality and size. The learner is told both
                // numbers instead of a name, because 15 MB and 30 MB matter on a metered connection.
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    downloads.forEachIndexed { index, download ->
                        AppChip(
                            label = download.label,
                            selected = index == selectedVariant,
                            onClick = {
                                if (index == selectedVariant) return@AppChip
                                selectedVariant = index
                                manifest = null
                                refresh()
                            },
                        )
                    }
                }
                if (!showPage) {
                    SecondaryButton(
                        text = "باز کردن صفحهٔ دانلود",
                        onClick = { showPage = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (confirmDelete) AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text("مدل حذف شود؟") },
                    text = {
                        Text(
                            "مدل و هر فایل نیمه‌دانلود‌شده پاک می‌شود و " +
                                "${megabytes(storedBytes)} مگابایت آزاد می‌شود. صدای درس‌ها بعد از آن از " +
                                "موتور گوشی پخش می‌شود. برای برگرداندنش باید دوباره دانلود کنی.",
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                confirmDelete = false
                                scope.launch {
                                    withContext(Dispatchers.IO) { store.clear() }
                                    install = KittenInstall.Absent
                                    storedBytes = 0L
                                    installedVariant = null
                                    message = "مدل حذف شد؛ صدا از موتور دستگاه پخش می‌شود."
                                }
                            },
                        ) { Text("حذف") }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmDelete = false }) { Text("انصراف") }
                    },
                )
                if (showPage) {
                    // The page's address is held to the same rule that guards its own navigations.
                    // The initial load used to skip that check, so an entry pointing at another host
                    // would open there while every later tap was refused.
                    if (!KittenDownloadHost.allows(variant.pageUrl)) {
                        InfoBanner(
                            message = "نشانی صفحهٔ دانلود با میزبان‌های مجاز نمی‌خواند، پس باز نشد.",
                        )
                    }
                    pageError?.let { error ->
                        InfoBanner(message = error)
                        SecondaryButton(
                            text = "تلاش دوباره",
                            onClick = {
                                pageError = null
                                reloadTick++
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    // A page that fails must not lock the learner on a blank 420dp box.
                    SecondaryButton(
                        text = "بستن صفحهٔ دانلود",
                        onClick = {
                            showPage = false
                            pageError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (showPage && KittenDownloadHost.allows(variant.pageUrl)) AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                    factory = { context ->
                        WebView(context).apply {
                            webView = this
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            // Nothing the page shows is allowed to reach the phone's files.
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            // A drive's download step is usually behind a session cookie; without
                            // cookies the last tap answers 403 and the screen blames the model.
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            // The page may only reach the hosts its files come from: a drive can
                            // redirect, and an app that promised to be offline must not follow it
                            // anywhere. Blocked navigations say so instead of failing silently.
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    val target = request.url?.toString()
                                    if (KittenDownloadHost.allows(target)) return false
                                    message = "این صفحه می‌خواست به یک نشانی دیگر برود؛ برنامه فقط " +
                                        "صفحهٔ دانلود همان میزبان را باز می‌کند."
                                    return true
                                }

                                // Only the page itself: a missing image is not a failed page, and
                                // reporting it would teach the learner to ignore this line.
                                override fun onReceivedError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    error: WebResourceError,
                                ) {
                                    if (!request.isForMainFrame) return
                                    pageError = "صفحهٔ دانلود باز نشد. اینترنت را بررسی کن و دوباره " +
                                        "تلاش کن؛ می‌توانی بعداً هم دانلود را شروع کنی."
                                }
                            }
                            setDownloadListener { url, _, _, _, _ ->
                                // The page's own steps end here: the file URL it finally hands over
                                // is what the app stores, and only if it verifies.
                                installFrom(url, url.substringAfterLast('/').substringBefore('?'))
                            }
                            // Re-created for the chosen variant: the WebView holds the page, and
                            // swapping the URL under it would keep the previous session's state.
                            loadUrl(variant.pageUrl)
                        }
                    },
                    update = { view ->
                        if (view.url != variant.pageUrl) view.loadUrl(variant.pageUrl)
                    },
                )
            }
        }
    }
}

/** Bytes as whole megabytes, rounded down — the number a learner compares against free space. */
private fun megabytes(bytes: Long): String = bidiNumber((bytes / (1024 * 1024)).toInt())

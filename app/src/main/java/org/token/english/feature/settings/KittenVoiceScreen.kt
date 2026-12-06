package org.token.english.feature.settings

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import org.token.english.core.audio.kitten.KittenInstall
import org.token.english.core.audio.kitten.KittenManifest
import org.token.english.core.audio.kitten.KittenTransfer
import org.token.english.core.audio.kitten.KittenVoiceStore
import org.token.english.core.common.bidiNumber
import org.token.english.core.designsystem.AppSpacing
import org.token.english.core.designsystem.component.AppCard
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
 * The screen never claims the voice is in use: this pass installs the model. When no model is
 * installed the app speaks through the device's own engine, which is the behaviour that shipped.
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun KittenVoiceScreen(
    store: KittenVoiceStore,
    fetcher: KittenFetcher,
    onBack: () -> Unit,
    pageUrl: String = KittenCatalog.PAGE_URL,
    manifestUrl: String = KittenCatalog.MANIFEST_URL,
) {
    val scope = rememberCoroutineScope()
    var manifest by remember { mutableStateOf<KittenManifest?>(null) }
    var install by remember { mutableStateOf<KittenInstall>(KittenInstall.Absent) }
    var progress by remember { mutableStateOf<KittenTransfer?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }

    // The truth is on disk, not in this composable: a return from the screen, a failed download or
    // a cleared voice all re-read it.
    fun refresh() {
        scope.launch {
            install = withContext(Dispatchers.IO) {
                val known = manifest ?: fetcher.manifest(manifestUrl).also { manifest = it }
                if (known == null) KittenInstall.Absent else store.state(known)
            }
        }
    }

    fun installFrom(url: String, suggestedName: String?) {
        if (downloading) return
        downloading = true
        message = null
        scope.launch {
            val known = manifest ?: withContext(Dispatchers.IO) { fetcher.manifest(manifestUrl) }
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
                "مدل ذخیره و بررسی شد."
            } else {
                "دانلود کامل نشد یا فایل با فهرست نمی‌خواند؛ چیزی ذخیره نشد."
            }
            install = withContext(Dispatchers.IO) { store.state(known) }
        }
    }

    var webView by remember { mutableStateOf<WebView?>(null) }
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
                                "مدل نصب است: ${current.version} — " +
                                    "${bidiNumber((current.bytes / (1024 * 1024)).toInt())} مگابایت"
                            is KittenInstall.Partial ->
                                "نصب ناقص است: ${bidiNumber(current.present)} از " +
                                    "${bidiNumber(current.expected)} فایل. دانلود را از نو شروع کن."
                            KittenInstall.Absent -> "مدلی نصب نیست؛ صدا از موتور گفتار دستگاه پخش می‌شود."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    // Reported while it happens: a voice is tens of megabytes, and a screen that
                    // says nothing for that long reads as a broken button.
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
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { store.clear() }
                                    install = KittenInstall.Absent
                                    message = "مدل حذف شد؛ صدا از موتور دستگاه پخش می‌شود."
                                }
                            },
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
                Text(
                    text = "این صفحه مالِ محل نگهداری مدل است. مدل داخل برنامه نیست؛ فقط فایلِ " +
                        "دانلودشده در حافظهٔ داخلی همین برنامه و به‌صورت بررسی‌شده ذخیره می‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AndroidView(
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
                            webViewClient = WebViewClient()
                            setDownloadListener { url, _, _, _, _ ->
                                // The page's own steps end here: the file URL it finally hands over
                                // is what the app stores, and only if it verifies.
                                installFrom(url, url.substringAfterLast('/').substringBefore('?'))
                            }
                            loadUrl(pageUrl)
                        }
                    },
                )
            }
        }
    }
}

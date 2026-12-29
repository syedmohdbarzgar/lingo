import java.security.KeyStore
import java.util.Base64
import java.util.Properties
import org.token.english.content.ValidateContentTask
import org.token.english.content.EncryptReleaseAssetsTask
import org.token.english.content.ReleaseCipher

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
    alias(libs.plugins.compose.compiler)
}

// Room schema export (app/schemas) — required to write tested migrations.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Optional release signing: create keystore.properties (see AGENTS.md) before publishing.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun keystoreProp(name: String): String = keystoreProps.getProperty(name, "")

// Advertising ids (Adivery). Read from the untracked ads.properties, or the
// environment when no file exists; empty means ads are disabled, never a crash.
// Release builds encrypt these values with the release signing certificate before
// they reach BuildConfig; debug builds keep them readable for local testing.
val adsProps = Properties().apply {
    val f = rootProject.file("ads.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val AD_KEYS = listOf(
    "ADIVERY_KEY",
    "BANNER_PLACEMENT_ID",
    "INTERSTITIAL_PLACEMENT_ID",
    "NATIVE_PLACEMENT_ID",
    "REWARDED_PLACEMENT_ID",
)
val adValues = AD_KEYS.associateWith { adsProps.getProperty(it) ?: System.getenv(it).orEmpty() }

// The release signing certificate (public) binds encrypted assets and ad ids to
// the release key. Read at configuration time from keystore.properties; absent
// on a machine without a release key, which fail-closes release builds below.
val releaseCertificateBase64: String = run {
    val storePath = keystoreProp("storeFile")
    if (storePath.isEmpty()) return@run ""
    runCatching {
        val store = KeyStore.getInstance(
            rootProject.file(storePath),
            keystoreProp("storePassword").toCharArray(),
        )
        val certificate = store.getCertificate(keystoreProp("keyAlias")) ?: return@runCatching ""
        Base64.getEncoder().encodeToString(certificate.encoded)
    }.getOrDefault("")
}
val releaseCipherKey: ByteArray? = releaseCertificateBase64
    .takeIf { it.isNotEmpty() }
    ?.let { ReleaseCipher.keyFromCertificate(Base64.getDecoder().decode(it)) }

fun bcString(value: String): String = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "org.token.english"
    sourceSets {
        // Debug keeps the authored plain assets (tests and local inspection);
        // release packages only the build-time encrypted copies.
        getByName("main").assets.setSrcDirs(emptyList<String>())
        getByName("debug").assets.srcDir("src/main/assets")
        getByName("release").assets.srcDir(layout.buildDirectory.dir("generated/encryptedReleaseAssets").get().asFile)
    }
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "org.token.english"
        minSdk = 24
        targetSdk = 37
        // Bump versionCode by at least 1 for every store upload (docs/release.md
        // "Version number policy"); versionName is the human "MAJOR.MINOR".
        versionCode = 2
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Only ABIs that exist on a device the app can run on. Without this the
        // APK carried JNA's armeabi/mips/mips64 natives (dead since 2018) plus a
        // 32-bit x86 copy of libvosk — ~10 MB of payload nobody can load. arm64
        // covers current phones, armeabi-v7a old ones, x86_64 the emulator.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }

    }

    // One build per marketplace; each embeds its own billing SDK (AGENTS.md §4).
    flavorDimensions += "store"
    productFlavors {
        create("bazaar") {
            dimension = "store"
            buildConfigField("String", "STORE", "\"bazaar\"")
            buildConfigField("String", "STORE_NAME", "\"کافه بازار\"")
            // The app's own store page, used by Settings → «ارتباط با ناشر».
            // One value per flavor so the intent is the store's own documented one
            // instead of a guessed scheme: Cafe Bazaar's official intent guide gives
            // `bazaar://details?id=…` (and `setPackage("com.farsitel.bazaar")`),
            // with the public page at `cafebazaar.ir/app/<package>`.
            buildConfigField("String", "STORE_DEEP_LINK", "\"bazaar://details?id=\"")
            buildConfigField("String", "STORE_WEB_BASE", "\"https://cafebazaar.ir/app/\"")
            buildConfigField("String", "STORE_PACKAGE", "\"com.farsitel.bazaar\"")
            // The free-route offer may open Cafe Bazaar from this build (N-4).
            buildConfigField("boolean", "EXTERNAL_COMPANION_OFFER", "true")
        }
        create("myket") {
            dimension = "store"
            buildConfigField("String", "STORE", "\"myket\"")
            buildConfigField("String", "STORE_NAME", "\"مایکت\"")
            // Myket documents its own scheme for opening an app page
            // (`myket://details?id=…`, myket.ir knowledge base) with the public page
            // at `myket.ir/app/<package>`. STORE_PACKAGE stays EMPTY on purpose:
            // pinning this intent to `ir.mservices.market` is not documented (that
            // package id is documented for the billing service only), and the
            // `myket://` scheme already resolves to Myket alone — pinning would only
            // risk sending the user nowhere on a device where Myket is absent.
            buildConfigField("String", "STORE_DEEP_LINK", "\"myket://details?id=\"")
            buildConfigField("String", "STORE_WEB_BASE", "\"https://myket.ir/app/\"")
            buildConfigField("String", "STORE_PACKAGE", "\"\"")
            // Myket: the free-route offer opens Cafe Bazaar, and Zaribar has no verified
            // Myket listing (docs/debt.md), so this build shows no offer and builds no
            // store intent — a Myket learner pays through Myket or already holds the grant
            // from an install made anywhere (the grant follows the package, not the store).
            buildConfigField("boolean", "EXTERNAL_COMPANION_OFFER", "false")
        }
        create("googlePlay") {
            dimension = "store"
            buildConfigField("String", "STORE", "\"googlePlay\"")
            buildConfigField("String", "STORE_NAME", "\"Google Play\"")
            // Play is the exception: Google's "Linking to Google Play" guide documents
            // the HTTPS listing URL plus `setPackage("com.android.vending")` to open it
            // in the Play app — the `market://` details form is not what that guide
            // documents, so it is not used here. The same URL is both the deep link
            // and the browser fallback.
            buildConfigField(
                "String",
                "STORE_DEEP_LINK",
                "\"https://play.google.com/store/apps/details?id=\"",
            )
            buildConfigField(
                "String",
                "STORE_WEB_BASE",
                "\"https://play.google.com/store/apps/details?id=\"",
            )
            buildConfigField("String", "STORE_PACKAGE", "\"com.android.vending\"")
            // N-4 (decided v14, executed v65): a Play build never points at Cafe
            // Bazaar. Play's external-content-links program is US-only and requires
            // enrollment plus destination disclosure, so the free route is gated out
            // of this flavor rather than left to a policy read: no Play screen shows
            // the offer and `CompanionApp.openDownloadPage` returns early, which is
            // what keeps a Play review from seeing a link to another store.
            // Re-enabling it means complying with that program first — the switch is
            // this one value, and `PlayStoreLinkGateTest` fails if it flips back.
            buildConfigField("boolean", "EXTERNAL_COMPANION_OFFER", "false")
        }
    }

    signingConfigs {
        if (keystoreProp("storeFile").isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProp("storeFile"))
                storePassword = keystoreProp("storePassword")
                keyAlias = keystoreProp("keyAlias")
                keyPassword = keystoreProp("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            AD_KEYS.forEach { key -> buildConfigField("String", key, bcString(adValues[key].orEmpty())) }
        }
        release {
            AD_KEYS.forEach { key ->
                val raw = adValues[key].orEmpty()
                val value = if (raw.isNotEmpty() && releaseCipherKey != null) {
                    ReleaseCipher.encryptString(releaseCipherKey, raw)
                } else {
                    ""
                }
                buildConfigField("String", key, bcString(value))
            }
            // R8 code + resource optimization (AGP 9.3 optimization DSL).
            // Keep rules live in src/main/keepRules/*.keep; the default Android
            // rules (proguard-android-optimize.txt equivalent) come built in.
            optimization {
                enable = true
            }
            signingConfig = signingConfigs.findByName("release")
            // A release-only `ndk { abiFilters }` was tried here to drop x86_64 (22 MB of
            // compressed natives that only the emulator can use) and **measured to do
            // nothing**: AGP unions the build type's filters with `defaultConfig`'s, so the
            // packaged release APK still carried all three ABIs. Shrinking below that needs
            // ABI splits or an AAB, which changes what the stores receive — a release
            // decision, recorded in docs/debt.md.
        }
    }
    /**
     * Native payload, the one thing that makes this APK large.
     *
     * OnnxRuntime is 36 MB on arm64, 26 MB on armeabi-v7a and 45 MB on x86_64, and AGP 8+
     * stores `.so` files **uncompressed** by default so an install does not have to inflate
     * them. The Kitten voice is an optional download, but the runtime that reads it is not —
     * so the library is always in the APK, and uncompressed it was 137 MB of the 201 MB
     * debug APK. Compressing it again trades a few seconds of install for a download a
     * Bazaar user pays for on metered data (docs/debt.md).
     */
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // JVM unit tests: android.jar stubs are not mocked, and a ViewModel legitimately
    // reads android.os.SystemClock — let the stubs return defaults instead of
    // throwing "not mocked" (checklist B-6).
    testOptions {
        unitTests.isReturnDefaultValues = true
        // Compose screen smoke tests on the host JVM (checklist v15 B-6): Robolectric
        // needs the merged resources/manifest of the variant under test.
        unitTests.isIncludeAndroidResources = true
    }
}

// A release with no advertising ids would ship an app whose only income surface
// never loads. Fail the release build when any of the five ids is empty, and
// when the release signing key is missing (it encrypts assets + ad ids).
val missingAdIds = adValues.filterValues { it.isBlank() }.keys.sorted()
tasks.matching {
    (it.name.startsWith("assemble") || it.name.startsWith("bundle")) && it.name.contains("Release")
}.configureEach {
    // Local copy: a script-level val cannot be serialized by the configuration cache.
    val missing = missingAdIds
    val hasKey = releaseCertificateBase64.isNotEmpty()
    doFirst {
        if (!hasKey) {
            throw GradleException(
                "Release signing key is missing: keystore.properties must hold storeFile, " +
                    "storePassword and keyAlias before building a release; release assets and " +
                    "ad ids are encrypted with that key.",
            )
        }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Adivery ids are missing (${missing.joinToString()}): set them in ads.properties " +
                    "or the environment before building a release.",
            )
        }
    }
}

// Encrypt every asset for release and feed the generated directory to merge*ReleaseAssets.
val encryptReleaseAssets = tasks.register<EncryptReleaseAssetsTask>("encryptReleaseAssets") {
    sourceDir.set(layout.projectDirectory.dir("src/main/assets"))
    outputDir.set(layout.buildDirectory.dir("generated/encryptedReleaseAssets"))
    certificateBase64.set(releaseCertificateBase64)
}
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("ReleaseAssets") }.configureEach {
    dependsOn(encryptReleaseAssets)
}

// The free-access companion grant (checklist N-1) is only trustworthy when its
// signing digest is configured: with an empty digest set the app accepts any APK
// that merely declares `org.token.zaribar`, which is exactly the paywall bypass.
// The digest is public (a certificate hash, not a secret), so it lives in the
// Kotlin source and this gate reads it from there — release builds fail closed
// until the real Zaribar key is pasted in, the same stance as bazaarRsaKey above.
// Debug builds keep the runtime warning instead (AGENTS.md §4a / §10).
val companionSourceFile = file("src/main/java/org/token/english/core/billing/CompanionApp.kt")
tasks.matching {
    (it.name.startsWith("assemble") || it.name.startsWith("bundle")) && it.name.contains("Release")
}.configureEach {
    // Same local-copy rule as the bazaar gate above; the file is read at execution
    // time so pasting the digest takes effect without a clean build.
    val sourceFile = companionSourceFile
    doFirst {
        // Anchored to the *declaration* line: the constant is also named in the
        // object's KDoc, and `[^=]*` would happily run across it to the next `=`
        // anywhere in the file (`const val PACKAGE = …`). No match = fail closed.
        val digest = Regex("""val EXPECTED_SIGNING_SHA256[^\n]*?=\s*([^\n]*)""")
            .find(sourceFile.readText())
            ?.groupValues?.get(1)?.trim()
            .orEmpty()
        if (digest.isEmpty() || digest.startsWith("emptySet")) {
            throw GradleException(
                "CompanionApp.EXPECTED_SIGNING_SHA256 is empty — a release must not ship a free " +
                    "subscription that trusts the companion's package id alone (any APK declaring " +
                    "org.token.zaribar would unlock the paid tier). Paste the Zaribar release " +
                    "certificate digest from `keytool -printcert -jarfile zaribar.apk`.",
            )
        }
    }
}

// The offline speech model is the one release input that is fetched, not committed:
// ~40 MB of Vosk assets (`scripts/fetch_vosk_model.sh`, git-ignored). A release built
// from a clone that skipped the fetch would install and run, then fail at the first
// take with «مدل گفتار پیدا نشد» — a dead feature that no compiler can catch. Fail
// the release build instead, on the same three markers `scripts/release_check.sh`
// trusts: the `uuid` marker (written last, after the whole tree landed), `am/` and
// `graph/` (a recogniser cannot load without either).
val voskModelDir = file("src/main/assets/vosk/vosk-model-small-en-us-0.15")
tasks.matching {
    (it.name.startsWith("assemble") || it.name.startsWith("bundle")) && it.name.contains("Release")
}.configureEach {
    // Local copy, same reason as the two gates above: a script-level `val` cannot be
    // serialized by the configuration cache.
    val modelDir = voskModelDir
    doFirst {
        val complete = File(modelDir, "uuid").exists() &&
            File(modelDir, "am").isDirectory &&
            File(modelDir, "graph").isDirectory
        if (!complete) {
            throw GradleException(
                "The offline speech model is missing or incomplete at ${modelDir.path} — a " +
                    "release would ship conversation practice that can only say «مدل گفتار پیدا " +
                    "نشد». Run `bash scripts/fetch_vosk_model.sh` before building a release.",
            )
        }
    }
}

// The content gate (`validateContent`, wired into preBuild) — the rules live in
// buildSrc's ContentValidator, ONE Kotlin implementation shared with
// ContentValidationTest (see that test for why buildSrc: compiling :app runs
// preBuild, so a gate that needed :app compilation would cycle).
val validateContent = tasks.register<ValidateContentTask>("validateContent") {
    group = "verification"
    description = "Validates the bundled content JSON in src/main/assets/content."
    contentDir.set(layout.projectDirectory.dir("src/main/assets/content"))
}
// Gate every build on content validity: a dangling lessonId or an out-of-range
// correctIndex is a data bug the Kotlin compiler cannot see, and it would ship
// silently. Costs a few seconds, so it is always worth it.
tasks.named("preBuild") {
    dependsOn(validateContent)
}

// `DocCodeConsistencyTest` reads AGENTS.md, README.md, docs/ and
// .github/workflows/ci.yml through `File`, which Gradle cannot see — so after a doc
// or workflow edit the unit-test task reported UP-TO-DATE and the guard silently did
// not run. `:app:docGuard` is that one class on the same unit-test classpath: its
// inputs are those files, so a doc edit re-runs seconds of work instead of the whole
// ~600-test suite. The content tests keep their own `--rerun` rule: their assets are
// already covered by `validateContent` on every build.
//
// No variant is named here. The per-flavor unit-test tasks (`test*UnitTest`) are
// discovered as AGP creates them — a fourth flavor, or a second tested build type,
// is guarded with no edit to this file — and the guard borrows the classpath of the
// first one reported after configuration, because every flavor compiles the same shared `src/test`, which is
// where this class lives. A flavor-specific test class would need its own guard task:
// one task has one classpath.
val docGuard = tasks.register<Test>("docGuard") {
    group = "verification"
    description = "Docs + ci.yml consistency (DocCodeConsistencyTest) on the unit-test classpath."
    inputs.files(
        rootProject.file("AGENTS.md"),
        rootProject.file("README.md"),
        rootProject.file("docs"),
        rootProject.file(".github/workflows/ci.yml"),
        // The INTERNET comment is a promise the README repeats, so the guard reads it too.
        rootProject.file("app/src/main/AndroidManifest.xml"),
    ).withPropertyName("docsAndWorkflow")
    filter { includeTestsMatching("org.token.english.DocCodeConsistencyTest") }
    testLogging { events("failed") }
    // Without a unit-test variant to borrow from, the test runner would fail on an
    // empty classpath with «no tests found-ish» noise; name the real cause instead.
    doFirst {
        if (testClassesDirs.isEmpty) {
            throw GradleException(
                "docGuard has no classpath: :app has no `test*UnitTest` task to borrow one from. " +
                    "Keep at least one unit-tested variant, or give docGuard its own testClassesDirs.",
            )
        }
    }
}
// `preBuild` cannot depend on it: `docGuard` needs the compiled unit-test classpath,
// and `preBuild` sits above compilation, which made a task cycle. So `check` depends on
// it directly, and every unit-test task finalizes with it — that way CI's plain
// `:app:testBazaarDebugUnitTest` runs the guard even when the test task itself is
// UP-TO-DATE after a docs-only edit.
tasks.named("check") { dependsOn(docGuard) }
// Which variant the guard borrows from is settled once, here, and not inside a
// `configureEach` of the test tasks: at that point AGP has not yet assigned their
// `testClassesDirs`, so a snapshot taken there stayed empty and the guard ran
// NO-SOURCE. After configuration, every variant task exists and is final.
afterEvaluate {
    val unitTests = tasks.withType<Test>().matching {
        it.name.startsWith("test") && it.name.endsWith("UnitTest")
    }
    // One is enough, and borrowing all of them would make a docs edit compile every
    // flavor's test sources: each variant compiles the same shared `src/test`, which is
    // where this class lives.
    unitTests.firstOrNull()?.let { unitTest ->
        docGuard.configure {
            testClassesDirs = unitTest.testClassesDirs
            classpath = unitTest.classpath
        }
    }
    // Every variant finalizes with it, so CI's plain `:app:testBazaarDebugUnitTest`
    // still runs the guard when the test task itself is UP-TO-DATE after a docs edit.
    unitTests.configureEach { finalizedBy(docGuard) }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    // System splash compatibility: blank the default splash and hand off to the
    // custom SplashActivity (see themes.xml / SplashActivity.kt).
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)

    // Compose UI
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // Local persistence (offline-first)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)

    // Conversation practice: fully offline speech recognition (Vosk runs on-device
    // from a model bundled in assets — no network, no cloud recognizer; see
    // docs/connectivity.md). JNA is a hard requirement of vosk-android and must be
    // the @aar artifact, or the native library loader fails at runtime. The `@aar`
    // suffix is written here because version catalogs cannot carry a packaging
    // classifier (declared as `libs.jna` it resolves to the jar and breaks).
    implementation(libs.vosk.android)
    // Reads the downloaded Kitten voice: ONNX Runtime, CPU only (docs/debt.md).
    implementation(libs.onnxruntime.android)
    implementation("net.java.dev.jna:jna:${libs.versions.jna.get()}@aar")

    // Advertising (Adivery) — banners and interstitials for the free tier.
    implementation(libs.adivery.sdk)
    implementation(libs.play.services.ads.identifier)

    testImplementation(libs.junit)
    // Real org.json on the unit-test classpath (android.jar only has stubs).
    testImplementation(libs.org.json)
    // The shared content gate (buildSrc): ContentValidationTest runs the exact
    // rules `validateContent` enforces. buildSrc is fully built before this
    // script is evaluated, so its jar is already on disk — no task cycle.
    testImplementation(files(rootProject.file("buildSrc/build/libs/buildSrc.jar")))
    // ViewModel tests drive viewModelScope through a test Main dispatcher (B-6).
    testImplementation(libs.kotlinx.coroutines.test)
    // Screen smoke tests (checklist v15 B-6): one Compose assertion per main screen,
    // running on the host JVM via Robolectric — no emulator exists here, and a
    // dead androidTest suite would be a false signal. ui-test-manifest supplies the
    // host activity `createComposeRule` launches.
    testImplementation(libs.androidx.junit)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.robolectric)
    // A real SQLite engine on the host JVM: the only way to execute the Room
    // migration chain with actual learner rows in a unit test (no device/emulator
    // is available here). See DatabaseUpgradeTest.
    testImplementation(libs.sqlite.jdbc)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}

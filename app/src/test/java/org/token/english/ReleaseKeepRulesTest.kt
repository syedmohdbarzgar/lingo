package org.token.english

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Release-only guards that no debug build exercises: the R8 keep rules for the
 * reflection/JNI libraries (Vosk, JNA, ONNX Runtime), and the shared timeout on the
 * store gateways. A debug APK does not run R8 and the flavor gateways need a store
 * SDK and a store account, so the sources themselves are pinned here.
 */
class ReleaseKeepRulesTest {

    private fun file(path: String): File =
        listOf(File(path), File("app/$path")).firstOrNull(File::exists)
            ?: error("$path not found — run tests from the repo root or app/")

    @Test
    fun `the R8 keep rules cover the three JNI and reflection libraries`() {
        val rules = file("src/main/keepRules/rules.keep").readText()
        listOf(
            "-keep class com.sun.jna.** { *; }",
            "-keepclassmembers class * extends com.sun.jna.** { public *; }",
            "-keep class org.vosk.** { *; }",
            "-keep class ai.onnxruntime.** { *; }",
        ).forEach { rule ->
            assertTrue(
                "rules.keep must carry `$rule` — a release without it fails at JNI with UnsatisfiedLinkError",
                rules.contains(rule),
            )
        }
        assertFalse(
            "the stock Android Studio template comment is gone",
            rules.contains("fqcn.of.javascript.interface.for.webview"),
        )
    }

    @Test
    fun `every store call except checkout is bounded by the shared timeout`() {
        val gateways = listOf(
            "src/bazaar/java/org/token/english/billing/PlatformBillingGateway.kt",
            "src/myket/java/org/token/english/billing/PlatformBillingGateway.kt",
            "src/googlePlay/java/org/token/english/billing/PlatformBillingGateway.kt",
        )
        gateways.forEach { path ->
            val source = file(path).readText()
            val bounded = Regex("""withTimeoutOrNull\(STORE_CALL_TIMEOUT_MS\)""").findAll(source).count()
            assertTrue(
                "$path must bound initialize/fetchPlans/checkSubscription with STORE_CALL_TIMEOUT_MS (found $bounded)",
                bounded >= 3,
            )
        }
    }

    @Test
    fun `the Myket gateway never consumes a running receipt before checkout`() {
        val source = file("src/myket/java/org/token/english/billing/PlatformBillingGateway.kt").readText()
        assertFalse("no pre-checkout consume: a cancelled checkout must not delete the receipt", source.contains("consumeOwnedPurchases"))
        assertTrue(
            "an expired receipt is consumed only after a successful purchase",
            source.contains("consumeExpiredPurchases(h)"),
        )
    }
}

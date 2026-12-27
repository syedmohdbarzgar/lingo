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

}

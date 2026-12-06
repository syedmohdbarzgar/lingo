package org.token.english.core.audio

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import java.io.File

/**
 * Reads this phone's facts for [TtsEnginePlan].
 *
 * Everything here is a read of something the platform already knows (SDK level, ABIs, total RAM,
 * whether Google's engine is installed and enabled) plus one best-effort CPU check, and any of them
 * may be unavailable rather than wrong — so a failed read degrades to a conservative `false` instead
 * of throwing at a Settings screen.
 *
 * Reading another package's state needs package visibility on API 30+; `AndroidManifest.xml` declares
 * `com.google.android.tts` in `<queries>` for exactly this. It is not a permission.
 */
object DeviceCapabilities {

    /** Google's engine, the one the app can bind without shipping anything. */
    const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"

    /** Where Android keeps the learner's system-wide TTS engine choice. */
    private const val DEFAULT_ENGINE_SETTING = "tts_default_synth"

    /** CPU feature flags that only ARMv8.2 cores advertise (dot product is the reliable one). */
    private val ARM_V82_FLAGS = listOf("asimdrdm", "asimdfhm", "asimdhp")

    fun facts(context: Context): DeviceFacts {
        val manager = context.packageManager
        val (installed, enabled) = googleTts(manager)
        return DeviceFacts(
            sdkInt = Build.VERSION.SDK_INT,
            abis = Build.SUPPORTED_ABIS?.toList().orEmpty(),
            ramMb = totalRamMb(context),
            armV82 = supportsArmV82(),
            googleTtsInstalled = installed,
            googleTtsEnabled = enabled,
        )
    }

    /**
     * The engine Android itself is set to use, or null when the platform does not say.
     *
     * Asked, not assumed: the engine record means "the device's own choice" when it is empty, so the
     * screen has to know which engine that is to mark exactly one chip as selected. The setting is
     * the same `tts_default_synth` the system's own TTS screen writes; `TextToSpeech` has no public
     * accessor for it.
     */
    fun defaultEnginePackage(context: Context): String? = try {
        Settings.Secure.getString(context.contentResolver, DEFAULT_ENGINE_SETTING)
            ?.takeIf { it.isNotBlank() }
    } catch (unavailable: Exception) {
        null
    }

    private fun googleTts(manager: PackageManager): Pair<Boolean, Boolean> {
        val app: ApplicationInfo = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                manager.getApplicationInfo(GOOGLE_TTS_PACKAGE, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                manager.getApplicationInfo(GOOGLE_TTS_PACKAGE, 0)
            }
        } catch (missing: PackageManager.NameNotFoundException) {
            return false to false
        }
        // Installed-but-disabled is its own state: the learner can switch it back on in Android's
        // settings, and telling them "not installed" would send them to install what they have.
        return true to app.enabled
    }

    private fun totalRamMb(context: Context): Int {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return 0
        val info = ActivityManager.MemoryInfo()
        return try {
            manager.getMemoryInfo(info)
            (info.totalMem / (1024L * 1024L)).toInt()
        } catch (unavailable: Exception) {
            0
        }
    }

    /**
     * True when the CPU advertises an ARMv8.2-only feature.
     *
     * `/proc/cpuinfo` is the only source that does not need a native probe, and it is readable on the
     * devices that matter; a kernel that hides it (or a 32-bit userland on a 64-bit core) answers
     * false, which costs the learner a recommendation, never a wrong model.
     */
    fun supportsArmV82(): Boolean = try {
        val features = File("/proc/cpuinfo")
            .takeIf { it.canRead() }
            ?.readText()
            ?.lineSequence()
            ?.firstOrNull { it.startsWith("Features", ignoreCase = true) }
            ?.lowercase()
        features != null && ARM_V82_FLAGS.any { features.contains(it) }
    } catch (unreadable: Exception) {
        false
    }
}

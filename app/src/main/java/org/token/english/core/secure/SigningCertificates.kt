package org.token.english.core.secure

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Reads the app's own signing certificate bytes (public data). Release assets
 * and ad ids are encrypted with a key derived from these bytes at build time.
 */
object SigningCertificates {
    @Volatile
    private var cached: ByteArray? = null

    fun bytes(context: Context): ByteArray? {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val loaded = load(context.applicationContext)
            if (loaded != null) cached = loaded
            return loaded
        }
    }

    @Suppress("DEPRECATION")
    private fun load(context: Context): ByteArray? = try {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            info.signatures?.firstOrNull()?.toByteArray()
        }
    } catch (_: Exception) {
        null
    }
}

package com.oscar.lens.core.security

import android.content.Context
import android.content.pm.PackageManager
import java.security.MessageDigest

object SigningInfoHelper {

    fun getSigningSha1(context: Context): String {
        return runCatching {
            val pkgInfo = context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNING_CERTIFICATES,
            )
            val signingInfo = pkgInfo.signingInfo ?: return@runCatching "No disponible"
            val signatures = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return@runCatching "No disponible"
            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        }.getOrDefault("No disponible")
    }
}

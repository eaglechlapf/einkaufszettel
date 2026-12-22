package de.einkaufszettel.app.data

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import java.io.File

/**
 * Ist [apk] wirklich ein Update dieser App, also derselbe Paketname und dieselbe Signatur?
 * Android verhindert selbst, dass eine fremde Datei diese App ersetzt. Ein manipulierter Server könnte
 * aber eine ganz andere App als «Update» anbieten, darum wird sie gar nicht erst zum Installieren geöffnet.
 */
fun isUpdateOfThisApp(context: Context, apk: File): Boolean {
    // GET_SIGNATURES ist veraltet, liest bei APK-Dateien aber als einziges auf allen Versionen ab Android 8 zuverlässig
    @Suppress("DEPRECATION")
    val flags = PackageManager.GET_SIGNATURES
    val pm = context.packageManager
    val archive = pm.getPackageArchiveInfo(apk.path, flags) ?: return false
    if (archive.packageName != context.packageName) return false
    val own = signers(pm.getPackageInfo(context.packageName, flags))
    return own.isNotEmpty() && signers(archive) == own
}

@Suppress("DEPRECATION")
private fun signers(info: PackageInfo): Set<String> =
    info.signatures.orEmpty().map { it.toCharsString() }.toSet()

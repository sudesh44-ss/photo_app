package com.example.photo.engine.viewer

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri

enum class GoogleLensLaunchResult {
    LAUNCHED_DIRECT,
    LAUNCHED_CHOOSER,
    UNAVAILABLE;

    val isLaunched: Boolean
        get() = this != UNAVAILABLE
}

data class LensComponentCandidate(
    val packageName: String,
    val activityName: String,
    val label: String = ""
)

object GoogleLensLauncher {

    const val PACKAGE_GOOGLE_LENS = "com.google.ar.lens"
    const val PACKAGE_GOOGLE_APP = "com.google.android.googlequicksearchbox"

    /**
     * Resolves the best Google Lens target in priority order:
     * 1. Standalone Google Lens (`com.google.ar.lens`)
     * 2. Google App Lens / "Search image" activity (`com.google.android.googlequicksearchbox`)
     * Returns `null` if neither is present so callers can fall back gracefully.
     */
    fun selectBestLensCandidate(candidates: List<LensComponentCandidate>): LensComponentCandidate? {
        if (candidates.isEmpty()) return null

        val standalone = candidates.firstOrNull {
            it.packageName.equals(PACKAGE_GOOGLE_LENS, ignoreCase = true) &&
                it.activityName.isNotBlank()
        }
        if (standalone != null) return standalone

        val googleAppCandidates = candidates.filter {
            it.packageName.equals(PACKAGE_GOOGLE_APP, ignoreCase = true) &&
                it.activityName.isNotBlank()
        }
        if (googleAppCandidates.isEmpty()) return null

        return googleAppCandidates.firstOrNull { candidate ->
            val nameLower = candidate.activityName.lowercase()
            val labelLower = candidate.label.lowercase()
            nameLower.contains("lens") ||
                labelLower.contains("lens") ||
                labelLower.contains("search image")
        } ?: googleAppCandidates.first()
    }

    fun selectBestGoogleLensComponent(candidates: List<LensComponentCandidate>): ComponentName? =
        selectBestLensCandidate(candidates)?.let { ComponentName(it.packageName, it.activityName) }

    fun buildGoogleLensSendIntent(
        imageUri: Uri,
        targetComponent: ComponentName? = null
    ): Intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/*"
        putExtra(Intent.EXTRA_STREAM, imageUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        if (targetComponent != null) {
            component = targetComponent
        }
    }

    fun launch(context: Context, imageUri: Uri): GoogleLensLaunchResult {
        val pm = context.packageManager
        val baseIntent = buildGoogleLensSendIntent(imageUri).apply {
            runCatching {
                clipData = ClipData.newUri(context.contentResolver, "Google Lens Image", imageUri)
            }
        }

        val resolveInfos = runCatching {
            pm.queryIntentActivities(baseIntent, 0)
        }.getOrDefault(emptyList())

        val candidates = resolveInfos.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            val cls = info.activityInfo?.name ?: return@mapNotNull null
            val label = runCatching { info.loadLabel(pm)?.toString().orEmpty() }.getOrDefault("")
            LensComponentCandidate(packageName = pkg, activityName = cls, label = label)
        }

        val directComponent = selectBestGoogleLensComponent(candidates)
        if (directComponent != null) {
            val directIntent = buildGoogleLensSendIntent(imageUri, directComponent).apply {
                clipData = baseIntent.clipData
            }
            runCatching {
                context.grantUriPermission(
                    directComponent.packageName,
                    imageUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val started = runCatching {
                context.startActivity(directIntent)
                true
            }.getOrDefault(false)
            if (started) {
                return GoogleLensLaunchResult.LAUNCHED_DIRECT
            }
        }

        if (resolveInfos.isNotEmpty()) {
            val chooserIntent = Intent.createChooser(baseIntent, "Search with Google Lens").apply {
                clipData = baseIntent.clipData
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooserStarted = runCatching {
                context.startActivity(chooserIntent)
                true
            }.getOrDefault(false)
            if (chooserStarted) {
                return GoogleLensLaunchResult.LAUNCHED_CHOOSER
            }
        }

        return GoogleLensLaunchResult.UNAVAILABLE
    }
}

fun launchGoogleLens(context: Context, imageUri: Uri): GoogleLensLaunchResult =
    GoogleLensLauncher.launch(context, imageUri)

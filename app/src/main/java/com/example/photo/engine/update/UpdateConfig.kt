package com.example.photo.engine.update

import com.example.photo.BuildConfig

/**
 * Centralized configuration for GitHub Releases OTA distribution and update notifications.
 */
object UpdateConfig {
    const val GITHUB_OWNER = "sudesh44-ss"
    const val GITHUB_REPO = "photo_app"

    val LATEST_RELEASE_API_URL: String
        get() = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    val ALL_RELEASES_API_URL: String
        get() = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases?per_page=10"

    val RELEASES_PAGE_URL: String
        get() = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases"

    const val UPDATE_APK_FILENAME = "Glimpse-update.apk"

    const val UPDATE_NOTIFICATION_CHANNEL_ID = "app_updates"
    const val UPDATE_NOTIFICATION_CHANNEL_NAME = "App Updates"
    const val UPDATE_NOTIFICATION_ID = 3001
    const val EXTRA_OPEN_UPDATE_DIALOG = "OPEN_UPDATE_DIALOG"
    const val WORK_NAME_UPDATE_CHECK = "github_release_update_check_work"

    val currentVersionName: String
        get() = BuildConfig.VERSION_NAME
}

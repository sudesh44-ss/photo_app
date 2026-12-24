package com.example.photo.navigation

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Pure Kotlin String-list codec for persisting navigation [Screen] back stacks in Android's
 * [androidx.lifecycle.SavedStateHandle] without relying on Java Object Serialization.
 */
object ScreenBackStackCodec {

    private const val SEP = "|"
    private const val NULL_MARKER = "~NULL~"

    fun encode(backStack: List<Screen>): ArrayList<String> {
        val out = ArrayList<String>(backStack.size)
        for (screen in backStack) {
            out.add(encodeScreen(screen))
        }
        return out
    }

    fun decode(encoded: List<String>?): List<Screen> {
        if (encoded.isNullOrEmpty()) return listOf(Screen.TabScreen(MainTab.HOME))
        val decoded = encoded.mapNotNull(::decodeScreen)
        return decoded.ifEmpty { listOf(Screen.TabScreen(MainTab.HOME)) }
    }

    private fun enc(value: String?): String {
        if (value == null) return NULL_MARKER
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name())
    }

    private fun dec(token: String?): String? {
        if (token == null || token == NULL_MARKER) return null
        return runCatching { URLDecoder.decode(token, StandardCharsets.UTF_8.name()) }.getOrNull()
    }

    private fun pack(tag: String, vararg args: Any?): String = buildString {
        append(tag)
        for (arg in args) {
            append(SEP)
            append(enc(arg?.toString()))
        }
    }

    fun encodeScreen(screen: Screen): String = when (screen) {
        is Screen.TabScreen -> pack("TAB", screen.tab.name)
        Screen.Library -> "LIBRARY"
        is Screen.CategoryDetail -> pack("CAT", screen.categoryId)
        is Screen.CollectionDetail -> pack("COL", screen.collectionId)
        is Screen.Viewer -> pack("VIEWER", screen.screenshotId, screen.contextKey)
        is Screen.SimilarImages -> pack("SIM_IMG", screen.targetImageId)
        is Screen.QuickCompare -> pack("QCOMP", screen.firstId, screen.secondId)
        Screen.Scan -> "SCAN"
        Screen.RecycleBin -> "BIN"
        Screen.Duplicates -> "DUPES"
        Screen.SimilarPhotos -> "SIM_PHOTOS"
        Screen.OldImages -> "OLD_IMG"
        Screen.CompressPhotos -> "COMPRESS"
        Screen.FailedImages -> "FAILED"
        Screen.BlurryPhotos -> "BLURRY"
        Screen.LargeVideos -> "LARGE_VIDEOS"
        Screen.SavedNotes -> "SAVED_NOTES"
        Screen.Gifs -> "GIFS"
        Screen.PhotosViewSettings -> "SET_PHOTOS_VIEW"
        Screen.PhotoGridPlaybackSettings -> "SET_GRID_PLAYBACK"
        Screen.MemoriesSettings -> "SET_MEMORIES"
        Screen.MemoryTypesSettings -> "SET_MEMORY_TYPES"
        Screen.CreationsSettings -> "SET_CREATIONS"
        Screen.OrganizeOutfitsSettings -> "SET_OUTFITS"
        Screen.PermissionsSettings -> "SET_PERMISSIONS"
        Screen.Extensions -> "SET_EXTENSIONS"
        Screen.FontStyle -> "SET_FONT_STYLE"
        Screen.Language -> "SET_LANGUAGE"
        Screen.Settings -> "SETTINGS"
        Screen.BugReport -> "BUG_REPORT"
        Screen.AppUpdate -> "APP_UPDATE"
        Screen.SmartSidebarSettings -> "SIDEBAR_SET"
        Screen.SpaceManager -> "SPACE_MGR"
        Screen.Development -> "DEV"
        is Screen.SettingsSectionDetail -> pack("SET_SEC", screen.sectionKey)
        Screen.BackupRestore -> "BACKUP"
        Screen.HiddenFolders -> "HID_FOLDERS"
        Screen.HiddenPhotos -> "HID_PHOTOS"
        Screen.HiddenVideos -> "HID_VIDEOS"
        Screen.Videos -> "VIDEOS"
        is Screen.VideoFolderDetail -> pack("VID_FOLDER", screen.bucketId, screen.folderName)
        Screen.Archive -> "ARCHIVE"
        is Screen.DeviceFolderDetail -> pack("DEV_FOLDER", screen.bucketId, screen.folderName)
        is Screen.DocumentDetail -> pack("DOC", screen.docId, screen.title)
        Screen.Moments -> "MOMENTS"
        is Screen.MomentDetail -> pack("MOMENT", screen.momentId, screen.title, screen.startSlideshow)
        is Screen.PlaceDetail -> pack("PLACE", screen.placeId, screen.title)
        Screen.GeoClusterMap -> "GEO_MAP"
        is Screen.PersonDetail -> pack("PERSON", screen.personId)
        is Screen.FaceFeedback -> pack("FACE_FB", screen.imageId)
        is Screen.ImageEditor -> pack("IMG_EDIT", screen.screenshotId)
        Screen.Albums -> "ALBUMS"
        Screen.DeviceFolders -> "DEV_FOLDERS"
        Screen.AllPeople -> "ALL_PEOPLE"
        Screen.PeopleInMemories -> "PEOPLE_MEM"
        is Screen.CollectionsSeeAll -> pack("COL_ALL", screen.sectionKey)
        Screen.CollageMaker -> "COLLAGE"
        Screen.HighlightReel -> "HIGHLIGHT"
        Screen.GifMaker -> "GIF"
        Screen.PdfDocumentMaker -> "PDF"
        Screen.MoodsStudio -> "MOODS"
        is Screen.PromptStudio -> pack("PROMPT_STUDIO", screen.initialImageId, screen.autoStartExtraction)
        Screen.SwipeOrganizer -> "SWIPE_ORG"
        Screen.RecentImages -> "RECENT_IMG"
        Screen.RecentVideos -> "RECENT_VID"
        Screen.Notifications -> "NOTIFS"
        Screen.NotificationSettings -> "NOTIF_SET"
        Screen.NanoMusicWidgetPreview -> "NANO_MUSIC"
        Screen.YouTubePlayerSettings -> "YT_SET"
        Screen.HeartEffectsSettings -> "HEART_SET"
        is Screen.VideoPlayer -> pack(
            "VID_PLAY",
            screen.uriString,
            screen.title,
            screen.filePath,
            screen.durationMs,
            screen.sizeBytes,
            screen.folderBucketId,
            screen.cloudOwnerSubId,
            screen.cloudMediaId,
            screen.isPrivateVaultPlayback
        )
        is Screen.VideoEditor -> pack(
            "VID_EDIT",
            screen.uriString,
            screen.title,
            screen.initialPositionMs,
            screen.durationMs
        )
        is Screen.ReelsFeed -> pack("REELS", screen.folderBucketId, screen.initialVideoUri)
    }

    fun decodeScreen(raw: String): Screen? {
        if (raw.isBlank()) return null
        val p = raw.split(SEP)
        return when (p[0]) {
            "TAB" -> {
                val tab = dec(p.getOrNull(1))?.let { name ->
                    runCatching { MainTab.valueOf(name) }.getOrNull()
                } ?: MainTab.HOME
                Screen.TabScreen(tab)
            }
            "LIBRARY" -> Screen.Library
            "CAT" -> dec(p.getOrNull(1))?.let { Screen.CategoryDetail(it) }
            "COL" -> dec(p.getOrNull(1))?.let { Screen.CollectionDetail(it) }
            "VIEWER" -> dec(p.getOrNull(1))?.toLongOrNull()?.let { id ->
                Screen.Viewer(screenshotId = id, contextKey = dec(p.getOrNull(2)))
            }
            "SIM_IMG" -> dec(p.getOrNull(1))?.toLongOrNull()?.let { Screen.SimilarImages(it) }
            "QCOMP" -> {
                val a = dec(p.getOrNull(1))?.toLongOrNull()
                val b = dec(p.getOrNull(2))?.toLongOrNull()
                if (a != null && b != null) Screen.QuickCompare(a, b) else null
            }
            "SCAN" -> Screen.Scan
            "BIN" -> Screen.RecycleBin
            "DUPES" -> Screen.Duplicates
            "SIM_PHOTOS" -> Screen.SimilarPhotos
            "OLD_IMG" -> Screen.OldImages
            "COMPRESS" -> Screen.CompressPhotos
            "FAILED" -> Screen.FailedImages
            "BLURRY" -> Screen.BlurryPhotos
            "LARGE_VIDEOS" -> Screen.LargeVideos
            "SAVED_NOTES" -> Screen.SavedNotes
            "GIFS" -> Screen.Gifs
            "SET_PHOTOS_VIEW" -> Screen.PhotosViewSettings
            "SET_GRID_PLAYBACK" -> Screen.PhotoGridPlaybackSettings
            "SET_MEMORIES" -> Screen.MemoriesSettings
            "SET_MEMORY_TYPES" -> Screen.MemoryTypesSettings
            "SET_CREATIONS" -> Screen.CreationsSettings
            "SET_OUTFITS" -> Screen.OrganizeOutfitsSettings
            "SET_PERMISSIONS" -> Screen.PermissionsSettings
            "SET_EXTENSIONS" -> Screen.Extensions
            "SET_FONT_STYLE" -> Screen.FontStyle
            "SET_LANGUAGE" -> Screen.Language
            "SETTINGS" -> Screen.Settings
            "BUG_REPORT" -> Screen.BugReport
            "APP_UPDATE" -> Screen.AppUpdate
            "SIDEBAR_SET" -> Screen.SmartSidebarSettings
            "SPACE_MGR" -> Screen.SpaceManager
            "DEV" -> Screen.Development
            "SET_SEC" -> dec(p.getOrNull(1))?.let { Screen.SettingsSectionDetail(it) }
            "BACKUP" -> Screen.BackupRestore
            "HID_FOLDERS" -> Screen.HiddenFolders
            "HID_PHOTOS" -> Screen.HiddenPhotos
            "HID_VIDEOS" -> Screen.HiddenVideos
            "VIDEOS" -> Screen.Videos
            "VID_FOLDER" -> {
                val id = dec(p.getOrNull(1)) ?: return null
                val name = dec(p.getOrNull(2)) ?: return null
                Screen.VideoFolderDetail(id, name)
            }
            "ARCHIVE" -> Screen.Archive
            "DEV_FOLDER" -> {
                val id = dec(p.getOrNull(1)) ?: return null
                val name = dec(p.getOrNull(2)) ?: return null
                Screen.DeviceFolderDetail(id, name)
            }
            "DOC" -> {
                val id = dec(p.getOrNull(1)) ?: return null
                val title = dec(p.getOrNull(2)) ?: return null
                Screen.DocumentDetail(id, title)
            }
            "MOMENTS" -> Screen.Moments
            "MOMENT" -> {
                val id = dec(p.getOrNull(1)) ?: return null
                val title = dec(p.getOrNull(2)) ?: return null
                val slide = dec(p.getOrNull(3))?.toBooleanStrictOrNull() ?: false
                Screen.MomentDetail(id, title, slide)
            }
            "PLACE" -> {
                val id = dec(p.getOrNull(1)) ?: return null
                val title = dec(p.getOrNull(2)) ?: return null
                Screen.PlaceDetail(id, title)
            }
            "GEO_MAP" -> Screen.GeoClusterMap
            "PERSON" -> dec(p.getOrNull(1))?.toLongOrNull()?.let { Screen.PersonDetail(it) }
            "FACE_FB" -> dec(p.getOrNull(1))?.toLongOrNull()?.let { Screen.FaceFeedback(it) }
            "IMG_EDIT" -> dec(p.getOrNull(1))?.toLongOrNull()?.let { Screen.ImageEditor(it) }
            "ALBUMS" -> Screen.Albums
            "DEV_FOLDERS" -> Screen.DeviceFolders
            "ALL_PEOPLE" -> Screen.AllPeople
            "PEOPLE_MEM" -> Screen.PeopleInMemories
            "COL_ALL" -> dec(p.getOrNull(1))?.let { Screen.CollectionsSeeAll(it) }
            "COLLAGE" -> Screen.CollageMaker
            "HIGHLIGHT" -> Screen.HighlightReel
            "GIF" -> Screen.GifMaker
            "PDF" -> Screen.PdfDocumentMaker
            "MOODS" -> Screen.MoodsStudio
            "PROMPT_STUDIO" -> Screen.PromptStudio(
                initialImageId = dec(p.getOrNull(1))?.toLongOrNull() ?: 0L,
                autoStartExtraction = dec(p.getOrNull(2))?.toBooleanStrictOrNull() ?: false
            )
            "SWIPE_ORG" -> Screen.SwipeOrganizer
            "RECENT_IMG" -> Screen.RecentImages
            "RECENT_VID" -> Screen.RecentVideos
            "NOTIFS" -> Screen.Notifications
            "NOTIF_SET" -> Screen.NotificationSettings
            "NANO_MUSIC" -> Screen.NanoMusicWidgetPreview
            "YT_SET" -> Screen.YouTubePlayerSettings
            "HEART_SET" -> Screen.HeartEffectsSettings
            "VID_PLAY" -> {
                val uri = dec(p.getOrNull(1)) ?: return null
                val title = dec(p.getOrNull(2)) ?: return null
                Screen.VideoPlayer(
                    uriString = uri,
                    title = title,
                    filePath = dec(p.getOrNull(3)) ?: "",
                    durationMs = dec(p.getOrNull(4))?.toLongOrNull() ?: 0L,
                    sizeBytes = dec(p.getOrNull(5))?.toLongOrNull() ?: 0L,
                    folderBucketId = dec(p.getOrNull(6)),
                    cloudOwnerSubId = dec(p.getOrNull(7)),
                    cloudMediaId = dec(p.getOrNull(8))?.toLongOrNull() ?: 0L,
                    isPrivateVaultPlayback = dec(p.getOrNull(9))?.toBooleanStrictOrNull() ?: false
                )
            }
            "VID_EDIT" -> {
                val uri = dec(p.getOrNull(1)) ?: return null
                val title = dec(p.getOrNull(2)) ?: return null
                Screen.VideoEditor(
                    uriString = uri,
                    title = title,
                    initialPositionMs = dec(p.getOrNull(3))?.toLongOrNull() ?: 0L,
                    durationMs = dec(p.getOrNull(4))?.toLongOrNull() ?: 0L
                )
            }
            "REELS" -> Screen.ReelsFeed(
                folderBucketId = dec(p.getOrNull(1)),
                initialVideoUri = dec(p.getOrNull(2))
            )
            else -> null
        }
    }
}

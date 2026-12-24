package com.example.photo.navigation

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.photo.R
import com.example.photo.ui.theme.AppIcons
import java.io.Serializable

/**
 * The five primary navigation destinations for the floating split bottom navigation bar.
 */
enum class MainTab(
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    @param:DrawableRes val iconRes: Int
) : Serializable {
    HOME(
        title = "Home",
        selectedIcon = AppIcons.Home,
        unselectedIcon = AppIcons.Home,
        iconRes = R.drawable.ic_nav_home
    ),
    CATEGORIES(
        title = "Categories",
        selectedIcon = AppIcons.Categories,
        unselectedIcon = AppIcons.Categories,
        iconRes = R.drawable.ic_nav_categories
    ),
    SEARCH(
        title = "Search",
        selectedIcon = AppIcons.Search,
        unselectedIcon = AppIcons.Search,
        iconRes = R.drawable.ic_nav_search
    ),
    COLLECTIONS(
        title = "Collections",
        selectedIcon = AppIcons.Collections,
        unselectedIcon = AppIcons.Collections,
        iconRes = R.drawable.ic_nav_collections
    ),
    PHOTOS(
        title = "Photos",
        selectedIcon = AppIcons.CloudPhotos,
        unselectedIcon = AppIcons.CloudPhotos,
        iconRes = R.drawable.ic_nav_photos
    )
}

/**
 * Comprehensive screen destinations supported across the app navigation backstack.
 */
sealed class Screen : Serializable {
    data class TabScreen(val tab: MainTab) : Screen()
    object Library : Screen()
    data class CategoryDetail(val categoryId: String) : Screen()
    data class CollectionDetail(val collectionId: String) : Screen()
    data class Viewer(
        val screenshotId: Long,
        val contextKey: String? = null
    ) : Screen()
    data class SimilarImages(val targetImageId: Long) : Screen()
    data class QuickCompare(val firstId: Long, val secondId: Long) : Screen()
    object Scan : Screen()
    object RecycleBin : Screen()
    object Duplicates : Screen()
    object SimilarPhotos : Screen()
    object OldImages : Screen()
    object CompressPhotos : Screen()
    object FailedImages : Screen()
    object BlurryPhotos : Screen()
    object LargeVideos : Screen()
    object SavedNotes : Screen()
    object Gifs : Screen()
    object PhotosViewSettings : Screen()
    object PhotoGridPlaybackSettings : Screen()
    object MemoriesSettings : Screen()
    object MemoryTypesSettings : Screen()
    object CreationsSettings : Screen()
    object OrganizeOutfitsSettings : Screen()
    object PermissionsSettings : Screen()
    object Extensions : Screen()
    object FontStyle : Screen()
    object Language : Screen()
    object Settings : Screen()
    object BugReport : Screen()
    object AppUpdate : Screen()
    object SmartSidebarSettings : Screen()
    object SpaceManager : Screen()
    object Development : Screen()
    data class SettingsSectionDetail(val sectionKey: String) : Screen()
    object BackupRestore : Screen()
    object HiddenFolders : Screen()
    object HiddenPhotos : Screen()
    object HiddenVideos : Screen()
    object Videos : Screen()
    data class VideoFolderDetail(val bucketId: String, val folderName: String) : Screen()
    object Archive : Screen()
    data class DeviceFolderDetail(val bucketId: String, val folderName: String) : Screen()
    data class DocumentDetail(val docId: String, val title: String) : Screen()
    object Moments : Screen()
    data class MomentDetail(
        val momentId: String,
        val title: String,
        val startSlideshow: Boolean = false
    ) : Screen()
    data class PlaceDetail(val placeId: String, val title: String) : Screen()
    object GeoClusterMap : Screen()
    data class PersonDetail(val personId: Long) : Screen()
    data class FaceFeedback(val imageId: Long) : Screen()
    data class ImageEditor(val screenshotId: Long) : Screen()
    object Albums : Screen()
    object DeviceFolders : Screen()
    object AllPeople : Screen()
    object PeopleInMemories : Screen()
    data class CollectionsSeeAll(val sectionKey: String) : Screen()
    object CollageMaker : Screen()
    object HighlightReel : Screen()
    object GifMaker : Screen()
    object PdfDocumentMaker : Screen()
    object MoodsStudio : Screen()
    data class PromptStudio(
        val initialImageId: Long = 0L,
        val autoStartExtraction: Boolean = false
    ) : Screen()
    object SwipeOrganizer : Screen()
    object RecentImages : Screen()
    object RecentVideos : Screen()
    object Notifications : Screen()
    object NotificationSettings : Screen()
    object NanoMusicWidgetPreview : Screen()
    object YouTubePlayerSettings : Screen()
    object HeartEffectsSettings : Screen()
    data class VideoPlayer(
        val uriString: String,
        val title: String,
        val filePath: String = "",
        val durationMs: Long = 0L,
        val sizeBytes: Long = 0L,
        val folderBucketId: String? = null,
        val cloudOwnerSubId: String? = null,
        val cloudMediaId: Long = 0L,
        val isPrivateVaultPlayback: Boolean = false
    ) : Screen()
    data class VideoEditor(
        val uriString: String,
        val title: String,
        val initialPositionMs: Long = 0L,
        val durationMs: Long = 0L
    ) : Screen()
    data class ReelsFeed(
        val folderBucketId: String? = null,
        val initialVideoUri: String? = null
    ) : Screen()
}

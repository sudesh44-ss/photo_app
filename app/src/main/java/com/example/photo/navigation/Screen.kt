package com.example.photo.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import com.example.photo.ui.theme.AppIcons
import java.io.Serializable

/**
 * The four primary navigation destinations for the floating bottom navigation bar.
 */
enum class MainTab(
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) : Serializable {
    HOME(
        title = "Home",
        selectedIcon = AppIcons.Home,
        unselectedIcon = AppIcons.Home
    ),
    CATEGORIES(
        title = "Categories",
        selectedIcon = AppIcons.Categories,
        unselectedIcon = AppIcons.Categories
    ),
    SEARCH(
        title = "Search",
        selectedIcon = AppIcons.Search,
        unselectedIcon = AppIcons.Search
    ),
    COLLECTIONS(
        title = "Collections",
        selectedIcon = AppIcons.Collections,
        unselectedIcon = AppIcons.Collections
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
    object Scan : Screen()
    object RecycleBin : Screen()
    object Settings : Screen()
    data class SettingsSectionDetail(val sectionKey: String) : Screen()
    object BackupRestore : Screen()
    object HiddenFolders : Screen()
    object HiddenPhotos : Screen()
}

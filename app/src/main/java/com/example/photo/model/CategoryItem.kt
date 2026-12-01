package com.example.photo.model

/**
 * Represents a dynamically discovered or user-managed category.
 */
data class CategoryItem(
    val id: String,
    val name: String,
    val iconName: String = "folder",
    val colorHex: String? = null,
    val imageCount: Int = 0,
    val parentId: String? = null,
    val isHidden: Boolean = false,
    val isUserCreated: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val subcategories: List<CategoryItem> = emptyList(),
    val description: String? = null,
    val isNew: Boolean = false
)

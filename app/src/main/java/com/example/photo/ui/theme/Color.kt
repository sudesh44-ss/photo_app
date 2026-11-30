package com.example.photo.ui.theme

import androidx.compose.ui.graphics.Color

// ============================================================================
// 1. LIGHT MODE PALETTE (Soft Off-White)
// ============================================================================
val LightCanvasBackground = Color(0xFFF4F5F7)
val LightGlassCardFill = Color(0xFFFFFFFF)              // Crisp white card
val LightGlassSurfaceElevated = Color(0xFFF3F4F6)       // Inner sub-card surface #F3F4F6
val LightGlassIconRingFill = Color(0x0D000000)
val LightGlassBorder = Color(0x1F000000)                // 1.dp border
val LightGlassBorderSubtle = Color(0x14000000)
val LightGlassIconRingBorder = Color(0x1A000000)
val LightGlassChevronBorder = Color(0x20000000)
val LightFloatingNavBackground = Color(0xFFF8F9FA)      // Solid opaque light nav (anti-bleed)
val LightFloatingNavBorder = Color(0x1A000000)
val LightTextPrimary = Color(0xFF0A0A0A)                // Deep Pitch Black
val LightTextSecondary = Color(0xFF4B5563)              // Dark slate gray (55%-70% legibility)
val LightTextMuted = Color(0xFF6B7280)                  // Muted slate gray

// ============================================================================
// 2. DARK MODE PALETTE (Rich Dark Slate/Charcoal - NOT #000000)
// ============================================================================
val DarkCanvasBackground = Color(0xFF131518)            // Rich Dark Slate/Charcoal
val DarkGlassCardFill = Color(0xFF1C1F24)               // Slate Glass Card
val DarkGlassSurfaceElevated = Color(0xFF252A30)        // Elevated Slate
val DarkGlassIconRingFill = Color(0x1AFFFFFF)
val DarkGlassBorder = Color(0x24FFFFFF)                 // 1.dp border
val DarkGlassBorderSubtle = Color(0x18FFFFFF)
val DarkGlassIconRingBorder = Color(0x28FFFFFF)
val DarkGlassChevronBorder = Color(0x30FFFFFF)
val DarkFloatingNavBackground = Color(0xFF09090B)       // Solid opaque dark nav (anti-bleed)
val DarkFloatingNavBorder = Color(0x26FFFFFF)
val DarkTextPrimary = Color(0xFFFFFFFF)
val DarkTextSecondary = Color(0x99FFFFFF)              // 60% White
val DarkTextMuted = Color(0x59FFFFFF)

// ============================================================================
// 3. AMOLED BLACK PALETTE (Pure Pitch Black)
// ============================================================================
val AmoledCanvasBackground = Color(0xFF000000)          // Pure Pitch Black
val AmoledGlassCardFill = Color(0x0DFFFFFF)             // rgba(255, 255, 255, 0.05)
val AmoledGlassSurfaceElevated = Color(0x14FFFFFF)      // rgba(255, 255, 255, 0.08)
val AmoledGlassIconRingFill = Color(0x0AFFFFFF)         // rgba(255, 255, 255, 0.04)
val AmoledGlassBorder = Color(0x1FFFFFFF)               // 1.dp border rgba(255, 255, 255, 0.12)
val AmoledGlassBorderSubtle = Color(0x14FFFFFF)
val AmoledGlassIconRingBorder = Color(0x24FFFFFF)
val AmoledGlassChevronBorder = Color(0x2EFFFFFF)
val AmoledFloatingNavBackground = Color(0xFF09090B)     // Solid opaque AMOLED black nav (anti-bleed)
val AmoledFloatingNavBorder = Color(0x26FFFFFF)
val AmoledTextPrimary = Color(0xFFFFFFFF)               // 100% White
val AmoledTextSecondary = Color(0x8CFFFFFF)             // 55% White
val AmoledTextMuted = Color(0x59FFFFFF)                 // 35% White

// Default AMOLED aliases for backward compatibility
val AmoledBackground = AmoledCanvasBackground
val GlassCardFill = AmoledGlassCardFill
val GlassSurfaceElevated = AmoledGlassSurfaceElevated
val GlassIconRingFill = AmoledGlassIconRingFill
val GlassPillActiveFill = Color(0x1AFFFFFF)
val GlassBorder = AmoledGlassBorder
val GlassBorderSubtle = AmoledGlassBorderSubtle
val GlassIconRingBorder = AmoledGlassIconRingBorder
val GlassChevronBorder = AmoledGlassChevronBorder
val GlassNavBorder = AmoledFloatingNavBorder
val DividerSubtle = Color(0x2EFFFFFF)
val FloatingNavBackground = AmoledFloatingNavBackground
val FloatingNavBorder = AmoledFloatingNavBorder
val TextPrimary = AmoledTextPrimary
val TextSecondary = AmoledTextSecondary
val TextMuted = AmoledTextMuted

// Status Indicators
val StatusSuccess = Color(0xFF34D399)
val StatusWarning = Color(0xFFFBBF24)
val StatusError = Color(0xFFF87171)
val StatusInfo = Color(0xFFFFFFFF)

// Semantic Surface Mappings
val LightBackground = LightCanvasBackground
val LightSurface = LightGlassCardFill
val LightSurfaceElevated = LightGlassSurfaceElevated
val LightSurfaceVariant = LightGlassIconRingFill
val LightOnBackground = LightTextPrimary
val LightOnSurface = LightTextPrimary
val LightOnSurfaceVariant = LightTextSecondary
val LightBorderSubtle = LightGlassBorder

val DarkBackground = DarkCanvasBackground
val DarkSurface = DarkGlassCardFill
val DarkSurfaceElevated = DarkGlassSurfaceElevated
val DarkSurfaceVariant = DarkGlassIconRingFill
val DarkOnBackground = DarkTextPrimary
val DarkOnSurface = DarkTextPrimary
val DarkOnSurfaceVariant = DarkTextSecondary
val DarkBorderSubtle = DarkGlassBorder

val AmoledSurface = AmoledGlassCardFill
val AmoledSurfaceVariant = AmoledGlassIconRingFill
val AmoledOnBackground = AmoledTextPrimary
val AmoledOnSurface = AmoledTextPrimary
val AmoledOnSurfaceVariant = AmoledTextSecondary
val AmoledBorderSubtle = AmoledGlassBorder

// ============================================================================
// 4. FLAT TRANSLUCENT PASTEL ACCENT PALETTE (for 42.dp Circular Icon Badges)
// ============================================================================
val PastelSkyCyan = Color(0xFF7DD3FC)       // Browse Library
val PastelPeriwinkle = Color(0xFFA5B4FC)    // Scan Device
val PastelCoralRose = Color(0xFFFDA4AF)     // Recycle Bin / Favorites
val PastelRosePink = Color(0xFFF9A8D4)      // Social Media
val PastelCornflowerBlue = Color(0xFF93C5FD)// Development / Code
val PastelWarmAmber = Color(0xFFFCD34D)     // Study Notes / Documents
val PastelMintEmerald = Color(0xFF6EE7B7)   // UPI / Payments / Finance
val PastelLavenderViolet = Color(0xFFC4B5FD)// Kotlin / Android
val PastelAquaTeal = Color(0xFF5EEAD4)      // SQL / Database
val PastelPeachOrange = Color(0xFFFDBA74)   // Java / Backend

val CategoryPastelPalette = listOf(
    PastelSkyCyan,
    PastelPeriwinkle,
    PastelCoralRose,
    PastelRosePink,
    PastelCornflowerBlue,
    PastelWarmAmber,
    PastelMintEmerald,
    PastelLavenderViolet,
    PastelAquaTeal,
    PastelPeachOrange
)

/**
 * Maps category/collection names deterministically to the refined flat pastel palette.
 */
fun getCategoryPastelColor(name: String): Color {
    val lower = name.lowercase().trim()
    return when {
        lower.contains("social") || lower.contains("media") || lower.contains("instagram") ||
        lower.contains("chat") || lower.contains("whatsapp") || lower.contains("twitter") ||
        lower.contains("facebook") || lower.contains("telegram") -> PastelRosePink
        lower.contains("dev") || lower.contains("code") || lower.contains("program") ||
        lower.contains("git") || lower.contains("tech") -> PastelCornflowerBlue
        lower.contains("study") || lower.contains("note") || lower.contains("book") ||
        lower.contains("read") || lower.contains("school") || lower.contains("college") ||
        lower.contains("education") -> PastelWarmAmber
        lower.contains("upi") || lower.contains("pay") || lower.contains("finance") ||
        lower.contains("money") || lower.contains("bank") || lower.contains("bill") ||
        lower.contains("invoice") || lower.contains("receipt") -> PastelMintEmerald
        lower.contains("kotlin") || lower.contains("android") -> PastelLavenderViolet
        lower.contains("sql") || lower.contains("data") || lower.contains("db") -> PastelAquaTeal
        lower.contains("java") || lower.contains("backend") || lower.contains("server") -> PastelPeachOrange
        lower.contains("favorite") || lower.contains("star") -> PastelCoralRose
        else -> {
            CategoryPastelPalette[kotlin.math.abs(name.hashCode()) % CategoryPastelPalette.size]
        }
    }
}

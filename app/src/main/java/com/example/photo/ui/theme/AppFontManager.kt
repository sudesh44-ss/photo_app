package com.example.photo.ui.theme

import android.content.Context
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Supported app-wide fonts: System Default plus 29 unique downloadable Google Fonts.
 */
enum class AppFont(val displayName: String, val googleFontName: String?) {
    SYSTEM_DEFAULT("System Default", null),
    RANCHO("Rancho", "Rancho"),
    MOUSE_MEMOIRS("Mouse Memoirs", "Mouse Memoirs"),
    JOST("Jost", "Jost"),
    FACULTY_GLYPHIC("Faculty Glyphic", "Faculty Glyphic"),
    TRUCULENTA("Truculenta", "Truculenta"),
    CHICLE("Chicle", "Chicle"),
    YANONE_KAFFEESATZ("Yanone Kaffeesatz", "Yanone Kaffeesatz"),
    FREEMAN("Freeman", "Freeman"),
    FJALLA_ONE("Fjalla One", "Fjalla One"),
    CAUSE("Cause", "Cause"),
    KURALE("Kurale", "Kurale"),
    DEVONSHIRE("Devonshire", "Devonshire"),
    BOOGALOO("Boogaloo", "Boogaloo"),
    ARIMA("Arima", "Arima"),
    CAPRIOLA("Capriola", "Capriola"),
    LATO("Lato", "Lato"),
    JULIUS_SANS_ONE("Julius Sans One", "Julius Sans One"),
    DYNAPUFF("DynaPuff", "DynaPuff"),
    ABORETO("Aboreto", "Aboreto"),
    COMBO("Combo", "Combo"),
    AMARANTE("Amarante", "Amarante"),
    STAATLICHES("Staatliches", "Staatliches"),
    PATHWAY_GOTHIC_ONE("Pathway Gothic One", "Pathway Gothic One"),
    BOLDONSE("Boldonse", "Boldonse"),
    LITER("Liter", "Liter"),
    MONA_SANS("Mona Sans", "Mona Sans"),
    OVERPASS("Overpass", "Overpass"),
    PRAGATI_NARROW("Pragati Narrow", "Pragati Narrow"),
    TUFFY("Tuffy", "Tuffy");

    companion object {
        fun fromStoredName(name: String?): AppFont =
            entries.firstOrNull { it.name == name } ?: SYSTEM_DEFAULT
    }
}

/**
 * Manages persisted font selection and provides downloadable Google Fonts via GMS.
 * Falls back safely to [FontFamily.Default] if font certificates are not yet configured
 * or if the device is offline.
 */
object AppFontManager {
    private const val PREFS_NAME = "glimpse_font_prefs"
    private const val KEY_SELECTED_FONT = "selected_app_font"
    private const val KEY_FONT_SCALE = "selected_font_scale"

    const val MIN_FONT_SCALE = 0.85f
    const val MAX_FONT_SCALE = 1.30f
    const val DEFAULT_FONT_SCALE = 1.00f
    const val FONT_SCALE_STEP = 0.05f

    private val _selectedFontFlow = MutableStateFlow(AppFont.SYSTEM_DEFAULT)
    val selectedFontFlow: StateFlow<AppFont> = _selectedFontFlow.asStateFlow()

    private val _fontScaleFlow = MutableStateFlow(DEFAULT_FONT_SCALE)
    val fontScaleFlow: StateFlow<Float> = _fontScaleFlow.asStateFlow()

    @Volatile
    private var initialized = false

    private val fontFamilyCache = HashMap<AppFont, FontFamily>()

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _selectedFontFlow.value = AppFont.fromStoredName(prefs.getString(KEY_SELECTED_FONT, null))
            val savedScale = prefs.getFloat(KEY_FONT_SCALE, DEFAULT_FONT_SCALE)
            _fontScaleFlow.value = clampAndSnapScale(savedScale)
            initialized = true
        }
    }

    fun selectFont(context: Context, font: AppFont) {
        _selectedFontFlow.value = font
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SELECTED_FONT, font.name)
            .apply()
    }

    fun setFontScale(context: Context, scale: Float) {
        val snapped = clampAndSnapScale(scale)
        _fontScaleFlow.value = snapped
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_FONT_SCALE, snapped)
            .apply()
    }

    fun clampAndSnapScale(raw: Float): Float {
        val clamped = raw.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
        val steps = kotlin.math.round((clamped - MIN_FONT_SCALE) / FONT_SCALE_STEP)
        return (MIN_FONT_SCALE + steps * FONT_SCALE_STEP).coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
    }

    fun resolveFontFamily(context: Context, appFont: AppFont): FontFamily {
        val gName = appFont.googleFontName ?: return FontFamily.Default
        synchronized(fontFamilyCache) {
            fontFamilyCache[appFont]?.let { return it }
        }
        val certArrayId = context.resources.getIdentifier(
            "com_google_android_gms_fonts_certs",
            "array",
            context.packageName
        )
        if (certArrayId == 0) {
            return FontFamily.Default
        }
        val provider = GoogleFont.Provider(
            providerAuthority = "com.google.android.gms.fonts",
            providerPackage = "com.google.android.gms",
            certificates = certArrayId
        )
        val googleFont = GoogleFont(gName)
        val family = runCatching {
            FontFamily(
                Font(googleFont = googleFont, fontProvider = provider, weight = FontWeight.Normal),
                Font(googleFont = googleFont, fontProvider = provider, weight = FontWeight.Medium),
                Font(googleFont = googleFont, fontProvider = provider, weight = FontWeight.SemiBold),
                Font(googleFont = googleFont, fontProvider = provider, weight = FontWeight.Bold)
            )
        }.getOrElse { FontFamily.Default }

        synchronized(fontFamilyCache) {
            fontFamilyCache[appFont] = family
        }
        return family
    }
}

/**
 * Builds the Material 3 [Typography] hierarchy with the chosen [FontFamily] and [fontScale]
 * applied consistently across Display, Headline, Title, Body, and Label roles.
 */
fun buildGlimpseTypography(
    fontFamily: FontFamily,
    fontScale: Float = AppFontManager.DEFAULT_FONT_SCALE
): Typography {
    val s = fontScale.coerceIn(AppFontManager.MIN_FONT_SCALE, AppFontManager.MAX_FONT_SCALE)
    return Typography(
        displayLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (32f * s).sp,
            lineHeight = (38f * s).sp,
            letterSpacing = (-0.25).sp
        ),
        displayMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (28f * s).sp,
            lineHeight = (34f * s).sp,
            letterSpacing = (-0.2).sp
        ),
        displaySmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (24f * s).sp,
            lineHeight = (30f * s).sp
        ),
        headlineLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (26f * s).sp,
            lineHeight = (32f * s).sp,
            letterSpacing = (-0.2).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (22f * s).sp,
            lineHeight = (28f * s).sp,
            letterSpacing = (-0.1).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (18f * s).sp,
            lineHeight = (24f * s).sp
        ),
        titleLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (18f * s).sp,
            lineHeight = (24f * s).sp
        ),
        titleMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (15f * s).sp,
            lineHeight = (20f * s).sp
        ),
        titleSmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (13f * s).sp,
            lineHeight = (18f * s).sp
        ),
        bodyLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (15f * s).sp,
            lineHeight = (22f * s).sp,
            letterSpacing = 0.15.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (13f * s).sp,
            lineHeight = (18f * s).sp,
            letterSpacing = 0.2.sp
        ),
        bodySmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (12f * s).sp,
            lineHeight = (16f * s).sp,
            letterSpacing = 0.2.sp
        ),
        labelLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (13f * s).sp,
            lineHeight = (18f * s).sp
        ),
        labelMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (12f * s).sp,
            lineHeight = (16f * s).sp
        ),
        labelSmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (11f * s).sp,
            lineHeight = (15f * s).sp
        )
    )
}

package com.example.photo.ui.theme

import android.content.Context
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.photo.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Supported app-wide fonts: System Default plus 28 unique bundled offline Google Fonts.
 */
enum class AppFont(val displayName: String, val googleFontName: String?) {
    SYSTEM_DEFAULT("System Default", null),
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
 * Manages persisted font selection and serves bundled offline `.ttf` font resources
 * from `app/src/main/res/font/` with zero network or certificate requirements.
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

    /** Bundled Editorial Serif (`Instrument Serif`) matching glimpse.sudeshcreation.shop. */
    val editorialSerifFamily: FontFamily by lazy {
        FontFamily(
            Font(R.font.instrument_serif_regular, FontWeight.Normal),
            Font(R.font.instrument_serif_regular, FontWeight.Medium),
            Font(R.font.instrument_serif_regular, FontWeight.SemiBold),
            Font(R.font.instrument_serif_regular, FontWeight.Bold)
        )
    }

    /** Bundled Editorial Sans (`Plus Jakarta Sans`) matching glimpse.sudeshcreation.shop. */
    val editorialSansFamily: FontFamily by lazy {
        FontFamily(
            Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
            Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
            Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
            Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold)
        )
    }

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

    private fun buildBundledFamily(appFont: AppFont): FontFamily = when (appFont) {
        AppFont.SYSTEM_DEFAULT -> FontFamily.Default
        AppFont.MOUSE_MEMOIRS -> FontFamily(
            Font(R.font.mouse_memoirs_regular, FontWeight.Normal),
            Font(R.font.mouse_memoirs_regular, FontWeight.Medium),
            Font(R.font.mouse_memoirs_regular, FontWeight.SemiBold),
            Font(R.font.mouse_memoirs_regular, FontWeight.Bold)
        )
        AppFont.JOST -> FontFamily(
            Font(R.font.jost_regular, FontWeight.Normal),
            Font(R.font.jost_medium, FontWeight.Medium),
            Font(R.font.jost_semibold, FontWeight.SemiBold),
            Font(R.font.jost_bold, FontWeight.Bold)
        )
        AppFont.FACULTY_GLYPHIC -> FontFamily(
            Font(R.font.faculty_glyphic_regular, FontWeight.Normal),
            Font(R.font.faculty_glyphic_regular, FontWeight.Medium),
            Font(R.font.faculty_glyphic_regular, FontWeight.SemiBold),
            Font(R.font.faculty_glyphic_regular, FontWeight.Bold)
        )
        AppFont.TRUCULENTA -> FontFamily(
            Font(R.font.truculenta_regular, FontWeight.Normal),
            Font(R.font.truculenta_medium, FontWeight.Medium),
            Font(R.font.truculenta_semibold, FontWeight.SemiBold),
            Font(R.font.truculenta_bold, FontWeight.Bold)
        )
        AppFont.CHICLE -> FontFamily(
            Font(R.font.chicle_regular, FontWeight.Normal),
            Font(R.font.chicle_regular, FontWeight.Medium),
            Font(R.font.chicle_regular, FontWeight.SemiBold),
            Font(R.font.chicle_regular, FontWeight.Bold)
        )
        AppFont.YANONE_KAFFEESATZ -> FontFamily(
            Font(R.font.yanone_kaffeesatz_regular, FontWeight.Normal),
            Font(R.font.yanone_kaffeesatz_medium, FontWeight.Medium),
            Font(R.font.yanone_kaffeesatz_semibold, FontWeight.SemiBold),
            Font(R.font.yanone_kaffeesatz_bold, FontWeight.Bold)
        )
        AppFont.FREEMAN -> FontFamily(
            Font(R.font.freeman_regular, FontWeight.Normal),
            Font(R.font.freeman_regular, FontWeight.Medium),
            Font(R.font.freeman_regular, FontWeight.SemiBold),
            Font(R.font.freeman_regular, FontWeight.Bold)
        )
        AppFont.FJALLA_ONE -> FontFamily(
            Font(R.font.fjalla_one_regular, FontWeight.Normal),
            Font(R.font.fjalla_one_regular, FontWeight.Medium),
            Font(R.font.fjalla_one_regular, FontWeight.SemiBold),
            Font(R.font.fjalla_one_regular, FontWeight.Bold)
        )
        AppFont.CAUSE -> FontFamily(
            Font(R.font.cause_regular, FontWeight.Normal),
            Font(R.font.cause_medium, FontWeight.Medium),
            Font(R.font.cause_semibold, FontWeight.SemiBold),
            Font(R.font.cause_bold, FontWeight.Bold)
        )
        AppFont.KURALE -> FontFamily(
            Font(R.font.kurale_regular, FontWeight.Normal),
            Font(R.font.kurale_regular, FontWeight.Medium),
            Font(R.font.kurale_regular, FontWeight.SemiBold),
            Font(R.font.kurale_regular, FontWeight.Bold)
        )
        AppFont.DEVONSHIRE -> FontFamily(
            Font(R.font.devonshire_regular, FontWeight.Normal),
            Font(R.font.devonshire_regular, FontWeight.Medium),
            Font(R.font.devonshire_regular, FontWeight.SemiBold),
            Font(R.font.devonshire_regular, FontWeight.Bold)
        )
        AppFont.BOOGALOO -> FontFamily(
            Font(R.font.boogaloo_regular, FontWeight.Normal),
            Font(R.font.boogaloo_regular, FontWeight.Medium),
            Font(R.font.boogaloo_regular, FontWeight.SemiBold),
            Font(R.font.boogaloo_regular, FontWeight.Bold)
        )
        AppFont.ARIMA -> FontFamily(
            Font(R.font.arima_regular, FontWeight.Normal),
            Font(R.font.arima_medium, FontWeight.Medium),
            Font(R.font.arima_semibold, FontWeight.SemiBold),
            Font(R.font.arima_bold, FontWeight.Bold)
        )
        AppFont.CAPRIOLA -> FontFamily(
            Font(R.font.capriola_regular, FontWeight.Normal),
            Font(R.font.capriola_regular, FontWeight.Medium),
            Font(R.font.capriola_regular, FontWeight.SemiBold),
            Font(R.font.capriola_regular, FontWeight.Bold)
        )
        AppFont.LATO -> FontFamily(
            Font(R.font.lato_regular, FontWeight.Normal),
            Font(R.font.lato_regular, FontWeight.Medium),
            Font(R.font.lato_bold, FontWeight.SemiBold),
            Font(R.font.lato_bold, FontWeight.Bold)
        )
        AppFont.JULIUS_SANS_ONE -> FontFamily(
            Font(R.font.julius_sans_one_regular, FontWeight.Normal),
            Font(R.font.julius_sans_one_regular, FontWeight.Medium),
            Font(R.font.julius_sans_one_regular, FontWeight.SemiBold),
            Font(R.font.julius_sans_one_regular, FontWeight.Bold)
        )
        AppFont.DYNAPUFF -> FontFamily(
            Font(R.font.dynapuff_regular, FontWeight.Normal),
            Font(R.font.dynapuff_medium, FontWeight.Medium),
            Font(R.font.dynapuff_semibold, FontWeight.SemiBold),
            Font(R.font.dynapuff_bold, FontWeight.Bold)
        )
        AppFont.ABORETO -> FontFamily(
            Font(R.font.aboreto_regular, FontWeight.Normal),
            Font(R.font.aboreto_regular, FontWeight.Medium),
            Font(R.font.aboreto_regular, FontWeight.SemiBold),
            Font(R.font.aboreto_regular, FontWeight.Bold)
        )
        AppFont.COMBO -> FontFamily(
            Font(R.font.combo_regular, FontWeight.Normal),
            Font(R.font.combo_regular, FontWeight.Medium),
            Font(R.font.combo_regular, FontWeight.SemiBold),
            Font(R.font.combo_regular, FontWeight.Bold)
        )
        AppFont.AMARANTE -> FontFamily(
            Font(R.font.amarante_regular, FontWeight.Normal),
            Font(R.font.amarante_regular, FontWeight.Medium),
            Font(R.font.amarante_regular, FontWeight.SemiBold),
            Font(R.font.amarante_regular, FontWeight.Bold)
        )
        AppFont.STAATLICHES -> FontFamily(
            Font(R.font.staatliches_regular, FontWeight.Normal),
            Font(R.font.staatliches_regular, FontWeight.Medium),
            Font(R.font.staatliches_regular, FontWeight.SemiBold),
            Font(R.font.staatliches_regular, FontWeight.Bold)
        )
        AppFont.PATHWAY_GOTHIC_ONE -> FontFamily(
            Font(R.font.pathway_gothic_one_regular, FontWeight.Normal),
            Font(R.font.pathway_gothic_one_regular, FontWeight.Medium),
            Font(R.font.pathway_gothic_one_regular, FontWeight.SemiBold),
            Font(R.font.pathway_gothic_one_regular, FontWeight.Bold)
        )
        AppFont.BOLDONSE -> FontFamily(
            Font(R.font.boldonse_regular, FontWeight.Normal),
            Font(R.font.boldonse_regular, FontWeight.Medium),
            Font(R.font.boldonse_regular, FontWeight.SemiBold),
            Font(R.font.boldonse_regular, FontWeight.Bold)
        )
        AppFont.LITER -> FontFamily(
            Font(R.font.liter_regular, FontWeight.Normal),
            Font(R.font.liter_regular, FontWeight.Medium),
            Font(R.font.liter_regular, FontWeight.SemiBold),
            Font(R.font.liter_regular, FontWeight.Bold)
        )
        AppFont.MONA_SANS -> FontFamily(
            Font(R.font.mona_sans_regular, FontWeight.Normal),
            Font(R.font.mona_sans_medium, FontWeight.Medium),
            Font(R.font.mona_sans_semibold, FontWeight.SemiBold),
            Font(R.font.mona_sans_bold, FontWeight.Bold)
        )
        AppFont.OVERPASS -> FontFamily(
            Font(R.font.overpass_regular, FontWeight.Normal),
            Font(R.font.overpass_medium, FontWeight.Medium),
            Font(R.font.overpass_semibold, FontWeight.SemiBold),
            Font(R.font.overpass_bold, FontWeight.Bold)
        )
        AppFont.PRAGATI_NARROW -> FontFamily(
            Font(R.font.pragati_narrow_regular, FontWeight.Normal),
            Font(R.font.pragati_narrow_regular, FontWeight.Medium),
            Font(R.font.pragati_narrow_bold, FontWeight.SemiBold),
            Font(R.font.pragati_narrow_bold, FontWeight.Bold)
        )
        AppFont.TUFFY -> FontFamily(
            Font(R.font.tuffy_regular, FontWeight.Normal),
            Font(R.font.tuffy_regular, FontWeight.Medium),
            Font(R.font.tuffy_bold, FontWeight.SemiBold),
            Font(R.font.tuffy_bold, FontWeight.Bold)
        )
    }

    @Suppress("UNUSED_PARAMETER")
    fun resolveFontFamily(context: Context, appFont: AppFont): FontFamily {
        synchronized(fontFamilyCache) {
            fontFamilyCache[appFont]?.let { return it }
        }
        val family = buildBundledFamily(appFont)
        synchronized(fontFamilyCache) {
            fontFamilyCache[appFont] = family
        }
        return family
    }
}

/**
 * Builds the Material 3 [Typography] hierarchy with the chosen [FontFamily] and [fontScale]
 * applied cleanly across Heading, Subheading, Sub-subheading, Paragraph/Body, and Labels.
 */
fun buildGlimpseTypography(
    fontFamily: FontFamily,
    fontScale: Float = AppFontManager.DEFAULT_FONT_SCALE,
    headingFontFamily: FontFamily = fontFamily
): Typography {
    val s = fontScale.coerceIn(AppFontManager.MIN_FONT_SCALE, AppFontManager.MAX_FONT_SCALE)
    return Typography(
        // Heading (28–32sp, Bold 700, -0.5sp tracking, 1.2x lineHeight)
        displayLarge = TextStyle(
            fontFamily = headingFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (32f * s).sp,
            lineHeight = (38.4f * s).sp,
            letterSpacing = (-0.5).sp
        ),
        displayMedium = TextStyle(
            fontFamily = headingFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (30f * s).sp,
            lineHeight = (36f * s).sp,
            letterSpacing = (-0.5).sp
        ),
        displaySmall = TextStyle(
            fontFamily = headingFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (28f * s).sp,
            lineHeight = (33.6f * s).sp,
            letterSpacing = (-0.4).sp
        ),
        headlineLarge = TextStyle(
            fontFamily = headingFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (28f * s).sp,
            lineHeight = (33.6f * s).sp,
            letterSpacing = (-0.5).sp
        ),
        // Subheading (20–22sp, SemiBold 600, 1.25x lineHeight)
        headlineMedium = TextStyle(
            fontFamily = headingFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (22f * s).sp,
            lineHeight = (27.5f * s).sp,
            letterSpacing = (-0.2).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = headingFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (20f * s).sp,
            lineHeight = (25f * s).sp
        ),
        titleLarge = TextStyle(
            fontFamily = headingFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (20f * s).sp,
            lineHeight = (25f * s).sp
        ),
        // Sub-subheading (16–17sp, Medium 500, 1.3x lineHeight)
        titleMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (17f * s).sp,
            lineHeight = (22.1f * s).sp
        ),
        titleSmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (16f * s).sp,
            lineHeight = (20.8f * s).sp
        ),
        // Paragraph / Body (14–15sp, Normal 400, 1.45x lineHeight)
        bodyLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (15f * s).sp,
            lineHeight = (21.75f * s).sp,
            letterSpacing = 0.1.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (14f * s).sp,
            lineHeight = (20.3f * s).sp,
            letterSpacing = 0.15.sp
        ),
        // Labels / Captions (12–13sp)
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

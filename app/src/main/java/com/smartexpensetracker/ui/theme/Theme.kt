@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartexpensetracker.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.smartexpensetracker.R

/**
 * Light or dark. The colours below read [dark], so every screen redraws in the other palette when
 * it changes. Set by MainActivity from the Settings choice (System, Light or Dark).
 */
internal object AppTheme {
    var dark by mutableStateOf(false)
    var mode by mutableStateOf("System")
        private set

    private const val PREFS = "settings"
    private const val KEY = "theme"
    val modes = listOf("System", "Light", "Dark")

    /** Reads the saved choice and works out light or dark for this configuration. */
    fun load(context: android.content.Context) {
        mode = context.getSharedPreferences(PREFS, 0).getString(KEY, "System") ?: "System"
        dark = resolve(context)
    }

    fun setMode(context: android.content.Context, value: String) {
        context.getSharedPreferences(PREFS, 0).edit().putString(KEY, value).apply()
        mode = value
        dark = resolve(context)
    }

    private fun resolve(context: android.content.Context): Boolean = when (mode) {
        "Dark" -> true
        "Light" -> false
        else -> (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
    }
}

private fun pick(light: Long, dark: Long) = Color(if (AppTheme.dark) dark else light)

/** App background (warm pale orange; warm near-black in dark mode). */
internal val Navy: Color get() = pick(0xFFFFF8F0, 0xFF17130F)
/** Cards, pop-ups and fields. */
internal val Panel: Color get() = pick(0xFFFFFFFF, 0xFF241F1A)
/** Soft warm tint behind grouped options and highlights. */
internal val SoftTint: Color get() = pick(0xFFFFF2E8, 0xFF2F2721)
/** Borders and dividers. */
internal val Hairline: Color get() = pick(0xFFF0DCCB, 0xFF3D342C)
internal val Purple: Color get() = pick(0xFFE85D32, 0xFFF07A50) // Warm orange accent
internal val Green: Color get() = pick(0xFF159B68, 0xFF3CC48A) // Income green
internal val Coral: Color get() = pick(0xFFE45555, 0xFFFF7B7B) // Expense red
internal val Muted: Color get() = pick(0xFF777B8A, 0xFFA8A29B)
internal val Ink: Color get() = pick(0xFF202235, 0xFFF2EAE2) // Primary text

// Body/UI font used by existing composables. Keep this system-font fallback so
// the project does not require separate Poppins font resources to compile.
internal val Poppins = FontFamily.SansSerif


// Cormorant Garamond typography used throughout Pennywise.
// Add these lowercase-named font files to app/src/main/res/font/:
// cormorant_regular.ttf, cormorant_medium.ttf, cormorant_semibold.ttf
// The app remains fully offline; fonts are bundled in the APK.
internal val LuxurySerif = FontFamily(
    Font(R.font.cormorant_regular, FontWeight.Normal),
    Font(R.font.cormorant_medium, FontWeight.Medium),
    Font(R.font.cormorant_semibold, FontWeight.SemiBold)
)


/** App-wide Material theme: warm light palette with the Cormorant serif on every text style. */
@Composable
internal fun PennywiseTheme(content: @Composable () -> Unit) {
    val base = Typography()
    MaterialTheme(
        colorScheme = if (AppTheme.dark) darkColorScheme(
            primary = Purple, onPrimary = Color.White, secondary = Green,
            background = Navy, onBackground = Ink, surface = Panel, onSurface = Ink,
            surfaceVariant = Panel, onSurfaceVariant = Muted, surfaceContainerHigh = Panel,
            surfaceContainer = Panel, surfaceContainerLow = Panel, outline = Hairline, error = Coral
        ) else lightColorScheme(
            primary = Purple,
            onPrimary = Color.White,
            secondary = Green,
            background = Navy,
            onBackground = Ink,
            surface = Panel,
            onSurface = Ink,
            surfaceVariant = Color.White,
            onSurfaceVariant = Muted,
            error = Coral
        ),
        typography = Typography(
            displayLarge = base.displayLarge.copy(fontFamily = LuxurySerif),
            displayMedium = base.displayMedium.copy(fontFamily = LuxurySerif),
            displaySmall = base.displaySmall.copy(fontFamily = LuxurySerif),
            headlineLarge = base.headlineLarge.copy(fontFamily = LuxurySerif),
            headlineMedium = base.headlineMedium.copy(fontFamily = LuxurySerif),
            headlineSmall = base.headlineSmall.copy(fontFamily = LuxurySerif),
            titleLarge = base.titleLarge.copy(fontFamily = LuxurySerif),
            titleMedium = base.titleMedium.copy(fontFamily = LuxurySerif),
            titleSmall = base.titleSmall.copy(fontFamily = LuxurySerif),
            bodyLarge = base.bodyLarge.copy(fontFamily = LuxurySerif),
            bodyMedium = base.bodyMedium.copy(fontFamily = LuxurySerif),
            bodySmall = base.bodySmall.copy(fontFamily = LuxurySerif),
            labelLarge = base.labelLarge.copy(fontFamily = LuxurySerif),
            labelMedium = base.labelMedium.copy(fontFamily = LuxurySerif),
            labelSmall = base.labelSmall.copy(fontFamily = LuxurySerif)
        ),
        content = content
    )
}

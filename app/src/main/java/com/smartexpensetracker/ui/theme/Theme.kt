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

internal val Navy = Color(0xFFFFF8F0) // Very light pale-orange app background
internal val Panel = Color(0xFFFFFFFF) // Clean white cards
internal val Purple = Color(0xFFE85D32) // Warm orange accent
internal val Green = Color(0xFF159B68) // Accessible income green
internal val Coral = Color(0xFFE45555) // Accessible expense red
internal val Muted = Color(0xFF777B8A)
internal val Ink = Color(0xFF202235) // Primary text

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
        colorScheme = lightColorScheme(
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

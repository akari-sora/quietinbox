package dev.quietinbox.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class QuietThemeMode { SYSTEM, LIGHT, DARK }

/** True when the current theme is dark; used by avatar palettes. */
val LocalQuietDark = staticCompositionLocalOf { false }

val QuietShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

private val base = Typography()

val QuietTypography = Typography(
    displayLarge = base.displayLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    displayMedium = base.displayMedium.copy(fontWeight = FontWeight.SemiBold),
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.SemiBold),
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.Medium),
    bodyLarge = base.bodyLarge.copy(lineHeight = 26.sp),
    bodyMedium = base.bodyMedium.copy(lineHeight = 22.sp),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Medium),
)

/**
 * [QuietTypography] for the language the app is shown in, which is not always the device's: before
 * Android 13 the in-app choice reaches the resources but not the default locale that text is laid out
 * with, and that decides how a word is divided and which shape a character shared by Chinese and
 * Japanese gets. With [hyphens] a word longer than the line is divided where the language divides it.
 */
private fun typographyFor(locales: LocaleList, hyphens: Boolean): Typography {
    fun TextStyle.fitted() = copy(localeList = locales, hyphens = if (hyphens) Hyphens.Auto else Hyphens.None)
    return with(QuietTypography) {
        copy(
            displayLarge = displayLarge.fitted(),
            displayMedium = displayMedium.fitted(),
            displaySmall = displaySmall.fitted(),
            headlineLarge = headlineLarge.fitted(),
            headlineMedium = headlineMedium.fitted(),
            headlineSmall = headlineSmall.fitted(),
            titleLarge = titleLarge.fitted(),
            titleMedium = titleMedium.fitted(),
            titleSmall = titleSmall.fitted(),
            bodyLarge = bodyLarge.fitted(),
            bodyMedium = bodyMedium.fitted(),
            bodySmall = bodySmall.fitted(),
            labelLarge = labelLarge.fitted(),
            labelMedium = labelMedium.fitted(),
            labelSmall = labelSmall.fitted(),
        )
    }
}

/**
 * For the text of a copy and the name of its sender: the direction of its own words, and never a
 * hyphen that its writer did not write.
 */
fun TextStyle.asWritten(): TextStyle = copy(textDirection = TextDirection.Content, hyphens = Hyphens.None)

/** From this font size on, words of a long language stop fitting a line. */
private const val HYPHENS_FROM_FONT_SCALE = 1.3f

@Composable
fun QuietInboxTheme(
    mode: QuietThemeMode = QuietThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        QuietThemeMode.SYSTEM -> isSystemInDarkTheme()
        QuietThemeMode.LIGHT -> false
        QuietThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colors: ColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> QuietDarkColors
        else -> QuietLightColors
    }
    val locales = LocalConfiguration.current.locales.toLanguageTags()
    val large = LocalDensity.current.fontScale >= HYPHENS_FROM_FONT_SCALE
    val typography = remember(locales, large) { typographyFor(LocaleList(locales), hyphens = large) }
    CompositionLocalProvider(LocalQuietDark provides dark) {
        MaterialExpressiveTheme(
            colorScheme = colors,
            motionScheme = if (reduceMotion) MotionScheme.standard() else MotionScheme.expressive(),
            shapes = QuietShapes,
            typography = typography,
            content = content,
        )
    }
}

/** Semantic colours for data-quality states, derived from the active scheme. */
object QualityColors {
    val verified: androidx.compose.ui.graphics.Color
        @Composable get() = MaterialTheme.colorScheme.primary
    val inferred: androidx.compose.ui.graphics.Color
        @Composable get() = MaterialTheme.colorScheme.secondary
    val uncertain: androidx.compose.ui.graphics.Color
        @Composable get() = MaterialTheme.colorScheme.tertiary
    val failed: androidx.compose.ui.graphics.Color
        @Composable get() = MaterialTheme.colorScheme.error
}

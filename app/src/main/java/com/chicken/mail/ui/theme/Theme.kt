package com.chicken.mail.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.chicken.mail.data.model.UiStyle

/** Exposes the active UI style (iOS Mail vs. Thunderbird) to all screens & components. */
val LocalUiStyle = staticCompositionLocalOf { UiStyle.IOS_MAIL }

/** Authentic Apple iOS system colors for Light & Dark modes. */
object AppleColors {
    val SystemBlueLight = Color(0xFF007AFF)
    val SystemBlueDark = Color(0xFF0A84FF)
    val SystemGreenLight = Color(0xFF34C759)
    val SystemGreenDark = Color(0xFF30D158)
    val SystemOrangeLight = Color(0xFFFF9500)
    val SystemOrangeDark = Color(0xFFFF9F0A)
    val SystemRedLight = Color(0xFFFF3B30)
    val SystemRedDark = Color(0xFFFF453A)
    val SystemPurpleLight = Color(0xFFAF52DE)
    val SystemPurpleDark = Color(0xFFBF5AF2)
    val SystemIndigo = Color(0xFF5856D6)
    val SystemTeal = Color(0xFF30B0C7)
}

/** Authentic Thunderbird for Android (Material 3) brand palette. */
object ThunderbirdColors {
    val BlueLight = Color(0xFF1373D9)
    val BlueDark = Color(0xFF7CC4FF)
    val DeepNavy = Color(0xFF1A2A40)
    val StarAmber = Color(0xFFF5A623)
    val ArchiveGreen = Color(0xFF2E7D32)
    val TrashRedLight = Color(0xFFBA1A1A)
    val TrashRedDark = Color(0xFFFFB4AB)
}

private val AppleLightColorScheme = lightColorScheme(
    primary = AppleColors.SystemBlueLight,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE5F1FF),
    onPrimaryContainer = Color(0xFF004099),
    secondary = Color(0xFF5856D6),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEFEFF4),
    onSecondaryContainer = Color(0xFF1C1C1E),
    tertiary = AppleColors.SystemOrangeLight,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFF3E0),
    onTertiaryContainer = Color(0xFF5C3300),
    error = AppleColors.SystemRedLight,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFE5E5),
    onErrorContainer = Color(0xFF8E0000),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFF2F2F7),
    onSurfaceVariant = Color(0xFF8E8E93),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F2F7),
    surfaceContainer = Color(0xFFF2F2F7),
    surfaceContainerHigh = Color(0xFFE5E5EA),
    surfaceContainerHighest = Color(0xFFD1D1D6),
    outline = Color(0xFFC7C7CC),
    outlineVariant = Color(0xFFC6C6C8)
)

private val AppleDarkColorScheme = darkColorScheme(
    primary = AppleColors.SystemBlueDark,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF0A2E5C),
    onPrimaryContainer = Color(0xFFD6EAFF),
    secondary = Color(0xFF5E5CE6),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF2C2C2E),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = AppleColors.SystemOrangeDark,
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFF3A2800),
    onTertiaryContainer = Color(0xFFFFD699),
    error = AppleColors.SystemRedDark,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF3D1214),
    onErrorContainer = Color(0xFFFFB4AB),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF1C1C1E),
    onSurfaceVariant = Color(0xFF8E8E93),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF1C1C1E),
    surfaceContainer = Color(0xFF1C1C1E),
    surfaceContainerHigh = Color(0xFF2C2C2E),
    surfaceContainerHighest = Color(0xFF3A3A3C),
    outline = Color(0xFF48484A),
    outlineVariant = Color(0xFF38383A)
)

private val ThunderbirdLightColorScheme = lightColorScheme(
    primary = ThunderbirdColors.BlueLight,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD4E7FF),
    onPrimaryContainer = Color(0xFF001C3B),
    secondary = Color(0xFF516075),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD5E4FA),
    onSecondaryContainer = Color(0xFF0E1D2F),
    tertiary = Color(0xFF6B5778),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF3DAFF),
    onTertiaryContainer = Color(0xFF251431),
    error = ThunderbirdColors.TrashRedLight,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF8FAFE),
    onBackground = Color(0xFF191C20),
    surface = Color(0xFFF8FAFE),
    onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFE0E6F0),
    onSurfaceVariant = Color(0xFF434852),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F4FA),
    surfaceContainer = Color(0xFFEBF0F7),
    surfaceContainerHigh = Color(0xFFE3E9F3),
    surfaceContainerHighest = Color(0xFFDCE3EE),
    outline = Color(0xFF747882),
    outlineVariant = Color(0xFFC4C8D2)
)

private val ThunderbirdDarkColorScheme = darkColorScheme(
    primary = ThunderbirdColors.BlueDark,
    onPrimary = Color(0xFF00325A),
    primaryContainer = Color(0xFF00497F),
    onPrimaryContainer = Color(0xFFD4E7FF),
    secondary = Color(0xFFB9C8DF),
    onSecondary = Color(0xFF233245),
    secondaryContainer = Color(0xFF39485C),
    onSecondaryContainer = Color(0xFFD5E4FA),
    tertiary = Color(0xFFD6BEE4),
    onTertiary = Color(0xFF3B2948),
    tertiaryContainer = Color(0xFF52405F),
    onTertiaryContainer = Color(0xFFF3DAFF),
    error = ThunderbirdColors.TrashRedDark,
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF11151B),
    onBackground = Color(0xFFE2E5EC),
    surface = Color(0xFF11151B),
    onSurface = Color(0xFFE2E5EC),
    surfaceVariant = Color(0xFF252C37),
    onSurfaceVariant = Color(0xFFA8B0BD),
    surfaceContainerLowest = Color(0xFF0B0F14),
    surfaceContainerLow = Color(0xFF181D25),
    surfaceContainer = Color(0xFF1E242E),
    surfaceContainerHigh = Color(0xFF282F3B),
    surfaceContainerHighest = Color(0xFF333B49),
    outline = Color(0xFF7A8392),
    outlineVariant = Color(0xFF3D4554)
)

private fun ColorScheme.toTrueAmoledBlack(): ColorScheme = copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF141416),
    surfaceContainer = Color(0xFF1C1C1E),
    surfaceContainerHigh = Color(0xFF262629),
    surfaceContainerHighest = Color(0xFF323236)
)

private val AppleTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 31.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.2).sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.15).sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.2).sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.15).sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.1).sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.1).sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.sp
    )
)

private val ThunderbirdTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.5.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.15.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.25.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp
    )
)

@Composable
fun ChickenTheme(
    uiStyle: UiStyle = UiStyle.IOS_MAIL,
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    amoledBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val baseScheme = when (uiStyle) {
        UiStyle.IOS_MAIL -> if (darkTheme) AppleDarkColorScheme else AppleLightColorScheme
        UiStyle.THUNDERBIRD -> {
            if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (darkTheme) ThunderbirdDarkColorScheme else ThunderbirdLightColorScheme
            }
        }
    }

    val colorScheme = if (darkTheme && amoledBlack) {
        baseScheme.toTrueAmoledBlack()
    } else {
        baseScheme
    }

    val typography = when (uiStyle) {
        UiStyle.IOS_MAIL -> AppleTypography
        UiStyle.THUNDERBIRD -> ThunderbirdTypography
    }

    CompositionLocalProvider(LocalUiStyle provides uiStyle) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}

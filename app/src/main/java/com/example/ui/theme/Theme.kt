package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.example.model.AppColorTheme

private val CyberCyanDarkColorScheme = darkColorScheme(
    primary = CyanPrimaryDark,
    onPrimary = CyanOnPrimaryDark,
    primaryContainer = SurfaceVariantDark,
    onPrimaryContainer = CyanPrimaryDark,
    secondary = BlueSecondaryDark,
    onSecondary = BlueOnSecondaryDark,
    tertiary = GreenTertiaryDark,
    onTertiary = GreenOnTertiaryDark,
    background = BackgroundDark,
    onBackground = CyanPrimaryDark,
    surface = SurfaceDark,
    onSurface = CyanPrimaryDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = BlueSecondaryDark,
    outline = OutlineDark
)

private val EmeraldMatrixDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldSurfaceVariant,
    onPrimaryContainer = EmeraldPrimary,
    secondary = EmeraldSecondary,
    onSecondary = EmeraldOnPrimary,
    tertiary = GreenTertiaryDark,
    onTertiary = GreenOnTertiaryDark,
    background = EmeraldBackground,
    onBackground = EmeraldPrimary,
    surface = EmeraldSurface,
    onSurface = EmeraldPrimary,
    surfaceVariant = EmeraldSurfaceVariant,
    onSurfaceVariant = EmeraldSecondary,
    outline = EmeraldOutline
)

private val SunsetAmberDarkColorScheme = darkColorScheme(
    primary = AmberPrimary,
    onPrimary = AmberOnPrimary,
    primaryContainer = AmberSurfaceVariant,
    onPrimaryContainer = AmberPrimary,
    secondary = AmberSecondary,
    onSecondary = AmberOnPrimary,
    tertiary = StatusYellow,
    onTertiary = AmberOnPrimary,
    background = AmberBackground,
    onBackground = AmberPrimary,
    surface = AmberSurface,
    onSurface = AmberPrimary,
    surfaceVariant = AmberSurfaceVariant,
    onSurfaceVariant = AmberSecondary,
    outline = AmberOutline
)

private val ElectricPurpleDarkColorScheme = darkColorScheme(
    primary = PurplePrimary,
    onPrimary = PurpleOnPrimary,
    primaryContainer = PurpleSurfaceVariant,
    onPrimaryContainer = PurplePrimary,
    secondary = PurpleSecondary,
    onSecondary = PurpleOnPrimary,
    tertiary = BlueSecondaryDark,
    onTertiary = BlueOnSecondaryDark,
    background = PurpleBackground,
    onBackground = PurplePrimary,
    surface = PurpleSurface,
    onSurface = PurplePrimary,
    surfaceVariant = PurpleSurfaceVariant,
    onSurfaceVariant = PurpleSecondary,
    outline = PurpleOutline
)

private val CrimsonRedDarkColorScheme = darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = CrimsonOnPrimary,
    primaryContainer = CrimsonSurfaceVariant,
    onPrimaryContainer = CrimsonPrimary,
    secondary = CrimsonSecondary,
    onSecondary = CrimsonOnPrimary,
    tertiary = AmberPrimary,
    onTertiary = AmberOnPrimary,
    background = CrimsonBackground,
    onBackground = CrimsonPrimary,
    surface = CrimsonSurface,
    onSurface = CrimsonPrimary,
    surfaceVariant = CrimsonSurfaceVariant,
    onSurfaceVariant = CrimsonSecondary,
    outline = CrimsonOutline
)

private val MidnightOledDarkColorScheme = darkColorScheme(
    primary = OledPrimary,
    onPrimary = OledOnPrimary,
    primaryContainer = OledSurfaceVariant,
    onPrimaryContainer = OledPrimary,
    secondary = OledSecondary,
    onSecondary = OledOnPrimary,
    tertiary = StatusGreen,
    onTertiary = OledOnPrimary,
    background = OledBackground,
    onBackground = OledPrimary,
    surface = OledSurface,
    onSurface = OledPrimary,
    surfaceVariant = OledSurfaceVariant,
    onSurfaceVariant = OledSecondary,
    outline = OledOutline
)

fun getColorSchemeForTheme(theme: AppColorTheme): ColorScheme {
    return when (theme) {
        AppColorTheme.CYBER_CYAN -> CyberCyanDarkColorScheme
        AppColorTheme.EMERALD_MATRIX -> EmeraldMatrixDarkColorScheme
        AppColorTheme.SUNSET_AMBER -> SunsetAmberDarkColorScheme
        AppColorTheme.ELECTRIC_PURPLE -> ElectricPurpleDarkColorScheme
        AppColorTheme.CRIMSON_RED -> CrimsonRedDarkColorScheme
        AppColorTheme.MIDNIGHT_OLED -> MidnightOledDarkColorScheme
    }
}

@Composable
fun MyApplicationTheme(
    appColorTheme: AppColorTheme = AppColorTheme.CYBER_CYAN,
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> getColorSchemeForTheme(appColorTheme)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

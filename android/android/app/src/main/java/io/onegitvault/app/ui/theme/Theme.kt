package io.onegitvault.app.ui.theme

import android.app.Activity
import android.content.ContextWrapper
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import io.onegitvault.app.data.AppThemeMode

object OgvColors {
    // Calm Midnight Slate + Dusk Coral signature palette (no purple!)
    val IbizaPink = Color(0xFFF4606C)
    val SunsetOrange = Color(0xFFFF9A5A)
    val DuskSlate = Color(0xFF2C3E50)
    val DuskCoral = Color(0xFFFD746C)
    val SunsetGradient = listOf(Color(0xFF2C3E50), Color(0xFFFD746C), Color(0xFFFF9A5A))
    val DuskGradient = listOf(Color(0xFF2C3E50), Color(0xFFB76263), Color(0xFFFD746C))

    // Eye-pleasing semantic accents
    val Indigo = Color(0xFFFD746C)
    val Sky = Color(0xFF64B5F6)
    val Emerald = Color(0xFF34D399)
    val Amber = Color(0xFFF5A65B)
    val Rose = Color(0xFFF4606C)
    val Violet = Color(0xFF7CA7FF)
}

// Dark Mode: Eye-pleasing Obsidian Slate (#0e131b -> #171f2c) paired with warm Dusk Coral (#fd746c) & Soft Amber
private val OgvDarkColors = darkColorScheme(
    primary = Color(0xFFFD746C),
    onPrimary = Color(0xFF280909),
    primaryContainer = Color(0xFF33232B),
    onPrimaryContainer = Color(0xFFFFDAD6),
    secondary = Color(0xFFFF9A5A),
    onSecondary = Color(0xFF2B1300),
    secondaryContainer = Color(0xFF342720),
    onSecondaryContainer = Color(0xFFFFE0CA),
    tertiary = Color(0xFF7CA7FF),
    background = Color(0xFF0E131B),
    onBackground = Color(0xFFEEF2F8),
    surface = Color(0xFF0E131B),
    onSurface = Color(0xFFEEF2F8),
    surfaceVariant = Color(0xFF1B2330),
    onSurfaceVariant = Color(0xFF9AA8BC),
    surfaceContainerLow = Color(0xFF131924),
    surfaceContainer = Color(0xFF171F2C),
    surfaceContainerHigh = Color(0xFF202A3A),
    outline = Color(0xFF324056),
    outlineVariant = Color(0xFF232E40),
)

// AMOLED Mode: Pure #000000 canvas + calm slate charcoal cards
private val AmoledColors = OgvDarkColors.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceVariant = Color(0xFF0E131B),
    surfaceContainerLow = Color(0xFF090C11),
    surfaceContainer = Color(0xFF10151E),
    surfaceContainerHigh = Color(0xFF18202D),
    outlineVariant = Color(0xFF202B3D),
)

// Light Mode: Dusk (#2c3e50 deep slate -> #b76263 dusty rose -> #fd746c vibrant coral)
private val CrispLightColors = lightColorScheme(
    primary = Color(0xFF2C3E50),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E8F0),
    onPrimaryContainer = Color(0xFF172330),
    secondary = Color(0xFFE0524B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE4E1),
    onSecondaryContainer = Color(0xFF5C1E1B),
    tertiary = Color(0xFFB76263),
    background = Color(0xFFFBF7F9),
    onBackground = Color(0xFF1E2936),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1E2936),
    surfaceVariant = Color(0xFFF4ECF0),
    onSurfaceVariant = Color(0xFF6B535D),
    surfaceContainerLow = Color(0xFFF8F2F5),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF0E5EA),
    outline = Color(0xFFD5C3CA),
    outlineVariant = Color(0xFFE9DCE1),
)

private val OgvTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 19.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.Bold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
    ),
)

private val OgvShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun OneGitVaultTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val darkTheme = when (themeMode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK, AppThemeMode.AMOLED -> true
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    if (!view.isInEditMode) {
        DisposableEffect(darkTheme) {
            var ctx = view.context
            while (ctx is ContextWrapper && ctx !is ComponentActivity) {
                ctx = ctx.baseContext
            }
            val componentActivity = ctx as? ComponentActivity
            componentActivity?.enableEdgeToEdge(
                statusBarStyle = if (darkTheme) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                },
                navigationBarStyle = if (darkTheme) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                },
            )
            val window = (ctx as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
            onDispose {}
        }
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val sys = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (themeMode == AppThemeMode.AMOLED) {
                sys.copy(
                    background = Color(0xFF000000),
                    surface = Color(0xFF000000),
                )
            } else {
                sys
            }
        }
        themeMode == AppThemeMode.AMOLED -> AmoledColors
        darkTheme -> OgvDarkColors
        else -> CrispLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = OgvTypography,
        shapes = OgvShapes,
        content = content,
    )
}

fun languageDotColor(language: String?): Color {
    return when (language?.lowercase()) {
        "kotlin" -> Color(0xFFA97BFF)
        "rust" -> Color(0xFFDEA584)
        "python" -> Color(0xFF3572A5)
        "typescript" -> Color(0xFF3178C6)
        "javascript" -> Color(0xFFF1E05A)
        "java" -> Color(0xFFB07219)
        "go" -> Color(0xFF00ADD8)
        "dart", "flutter" -> Color(0xFF00B4AB)
        "c++" -> Color(0xFFF34B7D)
        "c" -> Color(0xFF555555)
        "swift" -> Color(0xFFF05138)
        else -> Color(0xFF94A3B8)
    }
}

fun formatCompactCount(count: Long): String {
    return when {
        count >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", count / 1_000_000.0)
        count >= 1_000 -> String.format(java.util.Locale.US, "%.1fk", count / 1_000.0)
        else -> count.toString()
    }
}

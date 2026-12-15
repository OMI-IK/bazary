package mg.bazary.budget.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val White = Color(0xFFFFFFFF)

private val LightColors = lightColorScheme(
    primary = Green700,
    onPrimary = White,
    primaryContainer = Green100,
    onPrimaryContainer = Green900,
    secondary = Terracotta600,
    onSecondary = White,
    secondaryContainer = Terracotta100,
    onSecondaryContainer = Color(0xFF4A1C05),
    tertiary = SplashGold,
    onTertiary = Green900,
    tertiaryContainer = SplashGoldSoft,
    onTertiaryContainer = Green900,
    background = Cream,
    onBackground = Ink900,
    surface = Cream,
    onSurface = Ink900,
    surfaceVariant = Cream200,
    onSurfaceVariant = Ink700,
    outline = Cream300,
    error = ExpenseRed,
    errorContainer = Terracotta100,
    onErrorContainer = Color(0xFF4A1C05),
)

private val DarkColors = darkColorScheme(
    primary = Green200,
    onPrimary = Green900,
    primaryContainer = Green700,
    onPrimaryContainer = Green100,
    secondary = Color(0xFFE8A17A),
    onSecondary = Color(0xFF4A1C05),
    secondaryContainer = Color(0xFF6B3A1E),
    onSecondaryContainer = Terracotta100,
    tertiary = SplashGold,
    onTertiary = Green900,
    tertiaryContainer = Color(0xFF4A3B05),
    onTertiaryContainer = SplashGoldSoft,
    background = Dark0,
    onBackground = Color(0xFFEDE8E1),
    surface = Dark0,
    onSurface = Color(0xFFEDE8E1),
    surfaceVariant = Dark2,
    onSurfaceVariant = Color(0xFFD6CCC1),
    outline = Dark3,
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF6B2A24),
    onErrorContainer = Color(0xFFFFDAD5),
)

private val BazaryTypography = Typography()

@Composable
fun BazaryTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = BazaryTypography,
        content = content,
    )
}

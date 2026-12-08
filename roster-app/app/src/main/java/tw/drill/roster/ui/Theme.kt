package tw.drill.roster.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** 軍綠 + 卡其的配色，淺色、深色各一套。 */
private val Light = lightColorScheme(
    primary = Color(0xFF4A5D2A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8BF),
    onPrimaryContainer = Color(0xFF1A2508),
    secondary = Color(0xFF7A6638),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF1E3BC),
    onSecondaryContainer = Color(0xFF2A1F00),
    tertiary = Color(0xFFB4532A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDBCB),
    onTertiaryContainer = Color(0xFF3A0B00),
    background = Color(0xFFF5F4EC),
    onBackground = Color(0xFF1B1C17),
    surface = Color(0xFFF5F4EC),
    onSurface = Color(0xFF1B1C17),
    surfaceVariant = Color(0xFFE3E4D3),
    onSurfaceVariant = Color(0xFF45483B),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFAF4),
    surfaceContainer = Color(0xFFEFEEE5),
    surfaceContainerHigh = Color(0xFFE9E8DF),
    surfaceContainerHighest = Color(0xFFE3E3D9),
    outline = Color(0xFF76786A),
    outlineVariant = Color(0xFFC6C8B7),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB8CD8E),
    onPrimary = Color(0xFF253505),
    primaryContainer = Color(0xFF3A4B1C),
    onPrimaryContainer = Color(0xFFDCE8BF),
    secondary = Color(0xFFDCC89A),
    onSecondary = Color(0xFF3D2F07),
    secondaryContainer = Color(0xFF55461C),
    onSecondaryContainer = Color(0xFFF1E3BC),
    tertiary = Color(0xFFFFB592),
    onTertiary = Color(0xFF5A1C00),
    tertiaryContainer = Color(0xFF7D2E0D),
    onTertiaryContainer = Color(0xFFFFDBCB),
    background = Color(0xFF13150F),
    onBackground = Color(0xFFE4E3D9),
    surface = Color(0xFF13150F),
    onSurface = Color(0xFFE4E3D9),
    surfaceVariant = Color(0xFF45483B),
    onSurfaceVariant = Color(0xFFC6C8B7),
    surfaceContainerLowest = Color(0xFF0E100A),
    surfaceContainerLow = Color(0xFF1B1D16),
    surfaceContainer = Color(0xFF1F211A),
    surfaceContainerHigh = Color(0xFF2A2B24),
    surfaceContainerHighest = Color(0xFF35362E),
    outline = Color(0xFF909284),
    outlineVariant = Color(0xFF45483B),
)

/** 頂部漸層卡、完成狀態等額外顏色。 */
@Immutable
data class Extra(
    val heroTop: Color,
    val heroBottom: Color,
    val ok: Color,
    val okContainer: Color,
    val onOkContainer: Color,
)

private val LightExtra = Extra(
    heroTop = Color(0xFF34451A), heroBottom = Color(0xFF5E7536),
    ok = Color(0xFF2E7D32), okContainer = Color(0xFFD7EFD3), onOkContainer = Color(0xFF0C3A10),
)
private val DarkExtra = Extra(
    heroTop = Color(0xFF26331A), heroBottom = Color(0xFF3F5124),
    ok = Color(0xFF8FD18A), okContainer = Color(0xFF1E3B1E), onOkContainer = Color(0xFFCDEFC8),
)

val LocalExtra = staticCompositionLocalOf { LightExtra }

@Composable
fun RosterTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalExtra provides if (dark) DarkExtra else LightExtra) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            shapes = Shapes(
                small = RoundedCornerShape(10.dp),
                medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(24.dp),
            ),
            content = content,
        )
    }
}

package tw.drill.roster.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * 簡約風：大面積的米白／深灰，只留一個軍綠強調色，
 * 卡片用細線不用陰影，選取狀態用近黑色（深色模式用近白色）。
 */

private val Light = lightColorScheme(
    primary = Color(0xFF3D5A3B),
    // 深色提示膠囊上的「復原」
    inversePrimary = Color(0xFFABC8A1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4ECDF),
    onPrimaryContainer = Color(0xFF1C2B1A),
    secondary = Color(0xFF6F6248),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF0EBDF),
    onSecondaryContainer = Color(0xFF2B2416),
    tertiary = Color(0xFFB8513A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF9E4DD),
    onTertiaryContainer = Color(0xFF3D130A),
    background = Color(0xFFF5F5F2),
    onBackground = Color(0xFF17181A),
    surface = Color(0xFFF5F5F2),
    onSurface = Color(0xFF17181A),
    surfaceVariant = Color(0xFFEDEDE8),
    onSurfaceVariant = Color(0xFF6B6D67),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFBF9),
    surfaceContainer = Color(0xFFF0F0EC),
    surfaceContainerHigh = Color(0xFFEAEAE5),
    surfaceContainerHighest = Color(0xFFE3E3DE),
    outline = Color(0xFF9A9C95),
    outlineVariant = Color(0xFFE5E5E0),
    error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFABC8A1),
    inversePrimary = Color(0xFF3D5A3B),
    onPrimary = Color(0xFF15240F),
    primaryContainer = Color(0xFF283827),
    onPrimaryContainer = Color(0xFFDCE9D5),
    secondary = Color(0xFFD7C8A4),
    onSecondary = Color(0xFF2E2612),
    secondaryContainer = Color(0xFF39321F),
    onSecondaryContainer = Color(0xFFF0E6CC),
    tertiary = Color(0xFFF0A48E),
    onTertiary = Color(0xFF4A160A),
    tertiaryContainer = Color(0xFF47261D),
    onTertiaryContainer = Color(0xFFFFDDD3),
    background = Color(0xFF111211),
    onBackground = Color(0xFFECECE8),
    surface = Color(0xFF111211),
    onSurface = Color(0xFFECECE8),
    surfaceVariant = Color(0xFF242522),
    onSurfaceVariant = Color(0xFFA2A49D),
    surfaceContainerLowest = Color(0xFF1A1B19),
    surfaceContainerLow = Color(0xFF1C1D1B),
    surfaceContainer = Color(0xFF232421),
    surfaceContainerHigh = Color(0xFF2B2C29),
    surfaceContainerHighest = Color(0xFF343531),
    outline = Color(0xFF6E706A),
    outlineVariant = Color(0xFF2C2D2A),
)

/** 額外的顏色：選取用的「墨色」、完成狀態、中性名字底色。 */
@Immutable
data class Extra(
    val ink: Color,
    val onInk: Color,
    val chip: Color,
    val ok: Color,
    val okContainer: Color,
    val onOkContainer: Color,
    val dark: Boolean,
)

private val LightExtra = Extra(
    ink = Color(0xFF17181A), onInk = Color.White, chip = Color(0xFFF0F0EB),
    ok = Color(0xFF2F7D3A), okContainer = Color(0xFFE5F2E3), onOkContainer = Color(0xFF173B1C), dark = false,
)
private val DarkExtra = Extra(
    ink = Color(0xFFECECE8), onInk = Color(0xFF111211), chip = Color(0xFF2A2B28),
    ok = Color(0xFF8FD18A), okContainer = Color(0xFF1D2E1C), onOkContainer = Color(0xFFCFEBCB), dark = true,
)

val LocalExtra = staticCompositionLocalOf { LightExtra }

/** 人員名字可以選的底色。key 存在資料裡，顏色改了也不影響舊資料。 */
object PersonColors {
    data class Swatch(val key: String, val label: String, val light: Color, val dark: Color)

    val all = listOf(
        Swatch("red", "紅", Color(0xFFFFD9D6), Color(0xFF5A2A26)),
        Swatch("orange", "橘", Color(0xFFFFE3C7), Color(0xFF59381C)),
        Swatch("yellow", "黃", Color(0xFFFFF0B3), Color(0xFF524619)),
        Swatch("green", "綠", Color(0xFFD7EFCF), Color(0xFF26432A)),
        Swatch("teal", "青", Color(0xFFCBEDE6), Color(0xFF1E4540)),
        Swatch("blue", "藍", Color(0xFFD6E4FF), Color(0xFF243A5E)),
        Swatch("purple", "紫", Color(0xFFE7DCFF), Color(0xFF3D2F5E)),
        Swatch("pink", "粉", Color(0xFFFFDCEB), Color(0xFF5A2840)),
        Swatch("gray", "灰", Color(0xFFDDDDD8), Color(0xFF3E3F3B)),
    )

    fun find(key: String?): Swatch? = all.firstOrNull { it.key == key }
}

/** 某個人名字的底色；沒設定就回傳 fallback。 */
@Composable
@ReadOnlyComposable
fun personColor(key: String?, fallback: Color): Color {
    val s = PersonColors.find(key) ?: return fallback
    return if (LocalExtra.current.dark) s.dark else s.light
}

private val Type = Typography().let { t ->
    t.copy(
        headlineLarge = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.Medium),
    )
}

@Composable
fun RosterTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalExtra provides if (dark) DarkExtra else LightExtra) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            typography = Type,
            shapes = Shapes(
                small = RoundedCornerShape(12.dp),
                medium = RoundedCornerShape(20.dp),
                large = RoundedCornerShape(28.dp),
            ),
            content = content,
        )
    }
}

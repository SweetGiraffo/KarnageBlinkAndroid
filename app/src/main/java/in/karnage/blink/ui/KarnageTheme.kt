package `in`.karnage.blink.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val NothingRed = Color(0xFFE5252A)
val ObsidianBg = Color(0xFF0C0C0C)
val CardSurface = Color(0xFF171717)
val CardBorder = Color(0xFF2B2B2B)
val SubtleText = Color(0xFF9E9E9E)
val SuccessGreen = Color(0xFF34C759)
val WarningAmber = Color(0xFFFFBF00)

private val KarnageColorScheme = darkColorScheme(
    primary = NothingRed,
    onPrimary = Color.White,
    background = ObsidianBg,
    onBackground = Color.White,
    surface = CardSurface,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF222222),
    onSurfaceVariant = Color(0xFFCCCCCC),
    outline = CardBorder,
)

@Composable
fun KarnageTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KarnageColorScheme,
        content = content,
    )
}

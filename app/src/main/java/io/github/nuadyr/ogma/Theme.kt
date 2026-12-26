package io.github.nuadyr.ogma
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private fun c(v: Long) = Color(0xFF000000 or v)

private val n100 = c(0xF5F6F7)
private val n150 = c(0xEDEEF0)
private val n175 = c(0xE2E3E6)
private val n200 = c(0xE9EAEC)
private val n250 = c(0xD8D9DD)
private val n300 = c(0xD1D3D7)
private val n500 = c(0x888A96)
private val n600 = c(0x656672)
private val n700 = c(0x43444B)
private val n750 = c(0x36363B)
private val n800 = c(0x2C2C30)
private val n825 = c(0x212124)
private val n900 = c(0x1A1A1D)
private val n950 = c(0x111213)
private val b25 = c(0xCFCFE7)
private val b50 = c(0xBBBBDD)
private val b200 = c(0x8E90C7)
private val b500 = c(0x4A61A6)
private val b800 = c(0x223D55)
private val b900 = c(0x193142)
private val w100 = c(0xE6E3DA)
private val w200 = c(0xCDCAC1)
private val w300 = c(0xBEBBB2)

@Immutable
class OgmaColors(
    val route: Color,
    val pin: Color,
    val brand: Color,
    val onBrand: Color,
    val inkSoft: Color,
    val heading: Color,
)

private val lightExtras = OgmaColors(b500, c(0xB3261E), n900, n100, n700, n950)
private val darkExtras = OgmaColors(b200, c(0xFF8A80), n900, n100, w300, w100)
val LocalOgmaColors = staticCompositionLocalOf { lightExtras }

private val light =
    lightColorScheme(
        primary = b800,
        onPrimary = Color.White,
        primaryContainer = b25,
        onPrimaryContainer = b900,
        secondary = n700,
        onSecondary = Color.White,
        secondaryContainer = n200,
        onSecondaryContainer = n800,
        background = n100,
        onBackground = n950,
        surface = Color.White,
        onSurface = n950,
        surfaceVariant = n200,
        onSurfaceVariant = n700,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = n100,
        surfaceContainer = n150,
        surfaceContainerHigh = n175,
        surfaceContainerHighest = n250,
        outline = n600,
        outlineVariant = n300,
        error = c(0xC0262D),
        onError = Color.White,
        errorContainer = c(0xFBE4E7),
        onErrorContainer = c(0x7A0F1F),
        inverseSurface = n950,
        inverseOnSurface = n100,
        inversePrimary = b25,
    )
private val dark =
    darkColorScheme(
        primary = b50,
        onPrimary = n950,
        primaryContainer = b900,
        onPrimaryContainer = b25,
        secondary = w300,
        onSecondary = n950,
        secondaryContainer = n800,
        onSecondaryContainer = w200,
        background = n950,
        onBackground = w200,
        surface = n900,
        onSurface = w200,
        surfaceVariant = n800,
        onSurfaceVariant = w300,
        surfaceContainerLowest = n950,
        surfaceContainerLow = n900,
        surfaceContainer = n825,
        surfaceContainerHigh = n800,
        surfaceContainerHighest = n750,
        outline = n500,
        outlineVariant = n700,
        error = c(0xFF3333),
        onError = n950,
        errorContainer = c(0x330000),
        onErrorContainer = c(0xFF6666),
        inverseSurface = w200,
        inverseOnSurface = n950,
        inversePrimary = b900,
    )

private val base = Typography()

private fun androidx.compose.ui.text.TextStyle.serif() =
    copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold)

private val type =
    base.copy(
        titleLarge = base.titleLarge.serif(),
        titleMedium = base.titleMedium.serif(),
        titleSmall = base.titleSmall.serif(),
    )

@Composable
fun OgmaTheme(content: @Composable () -> Unit) {
    val night = isSystemInDarkTheme()
    CompositionLocalProvider(LocalOgmaColors provides if (night) darkExtras else lightExtras) {
        MaterialTheme(if (night) dark else light, Shapes(extraLarge = RoundedCornerShape(20.dp)), type, content)
    }
}

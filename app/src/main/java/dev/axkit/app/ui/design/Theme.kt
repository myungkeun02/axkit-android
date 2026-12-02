package dev.axkit.app.ui.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.axkit.app.R

/** The app's colours: a Material 3 tonal scheme around the ax-kit blue (page = surface container low, cards = lowest/container). */
@Immutable
data class AxColors(
    val accent: Color,
    val page: Color,
    val card: Color,
    val label: Color,
    val secondary: Color,
    val tertiary: Color,
    val separator: Color,
    val fill: Color,
    val dark: Boolean,
)

val LightAx = AxColors(
    accent = Color(0xFF2F6BFF), page = Color(0xFFF4F3FA), card = Color(0xFFFFFFFF), label = Color(0xFF1A1B21),
    secondary = Color(0xFF44464F), tertiary = Color(0xFF8F909A), separator = Color(0xFFC5C6D0), fill = Color(0xFFE8E7EF), dark = false,
)
val DarkAx = AxColors(
    accent = Color(0xFF8FAEFF), page = Color(0xFF121318), card = Color(0xFF1E1F25), label = Color(0xFFE3E1E9),
    secondary = Color(0xFFC5C6D0), tertiary = Color(0xFF8F909A), separator = Color(0xFF44464F), fill = Color(0xFF292A2F), dark = true,
)

/** Material 3 roles from the same blue (what Material Theme Builder makes from #2F6BFF), so M3 components match the app. */
private val LightScheme = lightColorScheme(
    primary = LightAx.accent, onPrimary = Color.White, primaryContainer = Color(0xFFDBE1FF), onPrimaryContainer = Color(0xFF00174B),
    secondary = Color(0xFF595E72), onSecondary = Color.White, secondaryContainer = Color(0xFFDDE1F9), onSecondaryContainer = Color(0xFF161B2C),
    tertiary = Color(0xFF735471), onTertiary = Color.White, tertiaryContainer = Color(0xFFFFD6F9), onTertiaryContainer = Color(0xFF2B122B),
    error = Color(0xFFBA1A1A), errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = LightAx.page, onBackground = LightAx.label, surface = LightAx.page, onSurface = LightAx.label,
    surfaceVariant = Color(0xFFE1E2EC), onSurfaceVariant = LightAx.secondary, outline = Color(0xFF757780), outlineVariant = LightAx.separator,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF4F3FA), surfaceContainer = Color(0xFFEEEDF4),
    surfaceContainerHigh = Color(0xFFE8E7EF), surfaceContainerHighest = Color(0xFFE3E1E9),
    inverseSurface = Color(0xFF2F3036), inverseOnSurface = Color(0xFFF1F0F7), inversePrimary = Color(0xFFB4C5FF),
)
private val DarkScheme = darkColorScheme(
    primary = DarkAx.accent, onPrimary = Color(0xFF002A78), primaryContainer = Color(0xFF1A3E9E), onPrimaryContainer = Color(0xFFDBE1FF),
    secondary = Color(0xFFC1C5DD), onSecondary = Color(0xFF2B3042), secondaryContainer = Color(0xFF41465A), onSecondaryContainer = Color(0xFFDDE1F9),
    tertiary = Color(0xFFE2BBDC), onTertiary = Color(0xFF422741), tertiaryContainer = Color(0xFF5A3D58), onTertiaryContainer = Color(0xFFFFD6F9),
    error = Color(0xFFFFB4AB), errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = DarkAx.page, onBackground = DarkAx.label, surface = DarkAx.page, onSurface = DarkAx.label,
    surfaceVariant = Color(0xFF44464F), onSurfaceVariant = DarkAx.secondary, outline = DarkAx.tertiary, outlineVariant = DarkAx.separator,
    surfaceContainerLowest = Color(0xFF0D0E13), surfaceContainerLow = Color(0xFF1A1B21), surfaceContainer = Color(0xFF1E1F25),
    surfaceContainerHigh = Color(0xFF292A2F), surfaceContainerHighest = Color(0xFF34343A),
    inverseSurface = Color(0xFFE3E1E9), inverseOnSurface = Color(0xFF2F3036), inversePrimary = LightAx.accent,
)

val LocalAx = staticCompositionLocalOf { LightAx }

/** iOS system tints. */
object SystemColor {
    val blue = Color(0xFF007AFF); val green = Color(0xFF34C759); val orange = Color(0xFFFF9500); val red = Color(0xFFFF3B30)
    val pink = Color(0xFFFF2D55); val purple = Color(0xFFAF52DE); val teal = Color(0xFF30B0C7); val indigo = Color(0xFF5856D6)
    val brown = Color(0xFFA2845E); val yellow = Color(0xFFFFCC00); val mint = Color(0xFF00C7BE); val cyan = Color(0xFF32ADE6); val gray = Color(0xFF8E8E93)
}

val Pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_semibold, FontWeight.SemiBold),
    Font(R.font.pretendard_bold, FontWeight.Bold),
)

/** iOS Dynamic Type sizes (large): largeTitle 34, title2 22, title3 20, headline 17 semibold, body 17, subheadline 15, footnote 13, caption 12. */
object AxType {
    private fun s(size: Int, weight: FontWeight = FontWeight.Normal, line: Int = (size * 1.3).toInt()) =
        TextStyle(fontFamily = Pretendard, fontSize = size.sp, fontWeight = weight, lineHeight = line.sp)
    val largeTitle = s(34, FontWeight.Bold, 41)
    val title = s(28, FontWeight.Bold)
    val title2 = s(22, FontWeight.Bold)
    val title3 = s(20, FontWeight.SemiBold)
    val headline = s(17, FontWeight.SemiBold, 22)
    val body = s(17, line = 23)
    val bodyBold = s(17, FontWeight.SemiBold, 23)
    val callout = s(16)
    val subheadline = s(15, line = 20)
    val subheadlineBold = s(15, FontWeight.SemiBold, 20)
    val footnote = s(13, line = 18)
    val footnoteBold = s(13, FontWeight.SemiBold, 18)
    val caption = s(12, line = 16)
    val captionBold = s(12, FontWeight.SemiBold, 16)
    val caption2 = s(11, line = 13)
}

object Theme {
    val corner = 16.dp
    val ax: AxColors @Composable get() = LocalAx.current
    /** The owner's own lines: a light tint, so the bots' words stay in front. */
    val ownerBubble: Color @Composable get() = LocalAx.current.accent.copy(alpha = 0.14f)
    /** A team's work log line: quieter than a spoken line (iOS tertiarySystemFill). */
    val statusBubble: Color @Composable get() = if (LocalAx.current.dark) Color(0x3D767680) else Color(0x1F767680)
    val assistantBubble: Color @Composable get() = LocalAx.current.card

    /** Used by the old 문서 universe screens only (iOS dropped it with the 3D view). */
    val layerPalette = listOf(SystemColor.blue, SystemColor.orange, SystemColor.pink, SystemColor.green, SystemColor.purple, SystemColor.teal, SystemColor.indigo, SystemColor.brown)
    fun layerColor(index: Int) = layerPalette[((index % layerPalette.size) + layerPalette.size) % layerPalette.size]

    fun effectColor(effects: List<String>): Color = when {
        effects.contains("pay") -> SystemColor.orange
        effects.contains("delete") -> SystemColor.red
        effects.contains("send") -> SystemColor.blue
        else -> SystemColor.green
    }
}

@Composable
fun AxTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ax = if (dark) DarkAx else LightAx
    val scheme = if (dark) DarkScheme else LightScheme
    val t = Typography(
        bodyLarge = AxType.body, bodyMedium = AxType.subheadline, bodySmall = AxType.footnote,
        titleLarge = AxType.title3, titleMedium = AxType.headline, titleSmall = AxType.subheadlineBold,
        labelLarge = AxType.subheadlineBold, labelMedium = AxType.caption, labelSmall = AxType.caption2,
        headlineLarge = AxType.largeTitle, headlineMedium = AxType.title, headlineSmall = AxType.title2,
    )
    CompositionLocalProvider(LocalAx provides ax) {
        MaterialTheme(colorScheme = scheme, typography = t, content = content)
    }
}

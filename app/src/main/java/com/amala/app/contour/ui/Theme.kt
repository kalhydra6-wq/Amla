package com.amala.app.contour.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Contour look (Apache-2.0, Chronosauros/contour): soft tonal blocks, big type,
 * one accent, depth from shadows only. Adapted to the Compose version used by Amla.
 */
@Immutable
data class Palette(
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val track: Color,
    val fill: Color,
    val text: Color,
    val textDim: Color,
    val textMute: Color,
    val grid: Color,
    val accent: Color,
    val onAccent: Color,
    val sunken: Color,
    val shadow: Color,
    val shadowAlpha: Float,
)

val DarkPalette = Palette(
    bg = Color(0xFF171615), surface = Color(0xFF242220), surface2 = Color(0xFF2E2B29),
    track = Color(0xFF3A3734), fill = Color(0xFFD9D5D0),
    text = Color(0xFFF3F0EC), textDim = Color(0xFFA39E98), textMute = Color(0xFF77726C),
    grid = Color(0xFF34312E), accent = Color(0xFFF07A3A), onAccent = Color(0xFF2B1A10),
    sunken = Color(0xFF121110), shadow = Color(0xFF000000), shadowAlpha = 1f,
)

val LightPalette = Palette(
    bg = Color(0xFFEFECE8), surface = Color(0xFFFAF8F5), surface2 = Color(0xFFE7E3DE),
    track = Color(0xFFE2DDD7), fill = Color(0xFF3A3633),
    text = Color(0xFF1D1B19), textDim = Color(0xFF6E6963), textMute = Color(0xFF9A948D),
    grid = Color(0xFFE9E5E0), accent = Color(0xFFF07A3A), onAccent = Color(0xFF2B1A10),
    sunken = Color(0xFFE6E2DD), shadow = Color(0xFF2B2118), shadowAlpha = 0.3f,
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }

val pal: Palette
    @Composable @ReadOnlyComposable get() = LocalPalette.current

enum class Lift { CARD, RAISED, HERO }

private fun elevation(level: Lift): androidx.compose.ui.unit.Dp = when (level) {
    Lift.CARD -> 3.dp
    Lift.RAISED -> 6.dp
    Lift.HERO -> 10.dp
}

/** Soft shadow under an element, per [level]. Put it before `background` / `clip`. */
@Composable
fun Modifier.lift(shape: Shape, level: Lift = Lift.CARD): Modifier {
    val p = pal
    return this.shadow(
        elevation = elevation(level),
        shape = shape,
        ambientColor = p.shadow.copy(alpha = 0.35f * p.shadowAlpha),
        spotColor = p.shadow.copy(alpha = 0.25f * p.shadowAlpha),
    )
}

/** Same depth for a block whose height changes (the Library block). */
@Composable
fun Modifier.liftAnyHeight(shape: Shape, level: Lift = Lift.CARD): Modifier = lift(shape, level)

/** Pressed-in top edge, drawn inside a surface. Put it after `background`. */
@Composable
fun Modifier.sink(shape: Shape, strength: Float = 1f): Modifier {
    val p = pal
    val alpha = (0.35f * strength.coerceIn(0f, 2f) * p.shadowAlpha).coerceIn(0f, 1f)
    return this.clip(shape).drawBehind {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(p.shadow.copy(alpha = alpha), Color.Transparent),
                startY = 0f,
                endY = 8.dp.toPx(),
            ),
            topLeft = Offset.Zero,
            size = Size(size.width, 8.dp.toPx()),
        )
    }
}

/**
 * Compatible stand-in for Contour's animated shadow cache: Amla's Compose
 * version has no ShadowContext, so the stepped animation uses graphicsLayer.
 * The signature is kept so copied screens compile unchanged.
 */
class ShadowSteps internal constructor(val color: Color, val shape: Shape)

@Composable
fun rememberShadowSteps(shape: Shape, color: Color): ShadowSteps =
    remember(shape, color) { ShadowSteps(color, shape) }

fun Modifier.steppedShadow(
    steps: ShadowSteps,
    radiusDp: () -> Float,
    offsetYDp: () -> Float,
    alpha: () -> Float,
): Modifier = graphicsLayer {
    shadowElevation = radiusDp().dp.toPx()
    translationY = offsetYDp().dp.toPx()
    this.alpha = alpha().coerceIn(0f, 1f)
}

/** Google Sans from the Pixel (no bundled font); the system sans elsewhere. */
@OptIn(ExperimentalTextApi::class)
val Display = FontFamily(
    Font(DeviceFontFamilyName("google-sans"), FontWeight.Normal),
    Font(DeviceFontFamilyName("google-sans"), FontWeight.Medium),
    Font(DeviceFontFamilyName("google-sans"), FontWeight.SemiBold),
    Font(DeviceFontFamilyName("google-sans"), FontWeight.Bold),
)

val TEXT_DIRECTION = TextDirection.ContentOrLtr

object Type {
    private fun s(size: Int, w: FontWeight, ls: TextUnit = 0.em) =
        TextStyle(fontFamily = Display, fontSize = size.sp, fontWeight = w, letterSpacing = ls, fontFeatureSettings = "tnum", textDirection = TEXT_DIRECTION)

    val screenTitle = s(38, FontWeight.Bold, (-0.01).em)
    val profileTitle = s(30, FontWeight.Bold, (-0.01).em)
    val value = s(18, FontWeight.SemiBold, 0.02.em)
    val paramLabel = s(7, FontWeight.SemiBold, 0.08.em)
    val chip = s(20, FontWeight.SemiBold)
    val rowName = s(18, FontWeight.Bold, (-0.015).em)
    val button = s(17, FontWeight.Bold, 0.04.em)
    val segment = s(13, FontWeight.SemiBold, 0.06.em)
    val label = s(12, FontWeight.SemiBold, 0.08.em)
    val sub = s(11, FontWeight.Medium, 0.14.em)
    val small = s(10, FontWeight.SemiBold, 0.08.em)
    val graph = s(11, FontWeight.Medium)
    val node = s(12, FontWeight.Bold)
}

private fun typography(): Typography {
    val t = Typography()
    fun TextStyle.f() = copy(fontFamily = Display, textDirection = TEXT_DIRECTION)
    return Typography(
        displayLarge = t.displayLarge.f(), displayMedium = t.displayMedium.f(), displaySmall = t.displaySmall.f(),
        headlineLarge = t.headlineLarge.f(), headlineMedium = t.headlineMedium.f(), headlineSmall = t.headlineSmall.f(),
        titleLarge = t.titleLarge.f(), titleMedium = t.titleMedium.f(), titleSmall = t.titleSmall.f(),
        bodyLarge = t.bodyLarge.f(), bodyMedium = t.bodyMedium.f(), bodySmall = t.bodySmall.f(),
        labelLarge = t.labelLarge.f(), labelMedium = t.labelMedium.f(), labelSmall = t.labelSmall.f(),
    )
}

private fun scheme(p: Palette, dark: Boolean) = if (dark) {
    darkColorScheme(
        primary = p.text, onPrimary = p.bg,
        primaryContainer = p.surface2, onPrimaryContainer = p.text,
        secondary = p.textDim, onSecondary = p.bg,
        secondaryContainer = p.surface2, onSecondaryContainer = p.text,
        tertiary = p.textDim, onTertiary = p.bg,
        background = p.bg, onBackground = p.text,
        surface = p.bg, onSurface = p.text,
        surfaceVariant = p.surface2, onSurfaceVariant = p.textDim,
        surfaceTint = Color.Transparent,
        surfaceContainerLowest = p.sunken, surfaceContainerLow = p.surface,
        surfaceContainer = p.surface, surfaceContainerHigh = p.surface2,
        surfaceContainerHighest = p.track,
        inverseSurface = p.text, inverseOnSurface = p.bg, inversePrimary = p.accent,
        outline = p.textMute, outlineVariant = p.track,
    )
} else {
    lightColorScheme(
        primary = p.text, onPrimary = p.surface,
        primaryContainer = p.surface2, onPrimaryContainer = p.text,
        secondary = p.textDim, onSecondary = p.surface,
        secondaryContainer = p.surface2, onSecondaryContainer = p.text,
        tertiary = p.textDim, onTertiary = p.surface,
        background = p.bg, onBackground = p.text,
        surface = p.bg, onSurface = p.text,
        surfaceVariant = p.surface2, onSurfaceVariant = p.textDim,
        surfaceTint = Color.Transparent,
        surfaceContainerLowest = p.surface, surfaceContainerLow = p.surface,
        surfaceContainer = p.surface, surfaceContainerHigh = p.surface2,
        surfaceContainerHighest = p.track,
        inverseSurface = p.text, inverseOnSurface = p.bg, inversePrimary = p.accent,
        outline = p.textMute, outlineVariant = p.track,
    )
}

private val TYPOGRAPHY = typography()

@Composable
fun ContourTheme(dark: Boolean, content: @Composable () -> Unit) {
    val p = if (dark) DarkPalette else LightPalette
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme(p, dark), typography = TYPOGRAPHY, content = content)
    }
}

const val DESIGN_WIDTH_DP = 411f
const val MAX_FONT_SCALE = 1.15f

fun fitDensity(screen: Density, widthPx: Int): Density = Density(
    density = if (widthPx > 0) minOf(screen.density, widthPx / DESIGN_WIDTH_DP) else screen.density,
    fontScale = minOf(screen.fontScale, MAX_FONT_SCALE),
)

val Tabular = TextStyle(fontFeatureSettings = "tnum", textDirection = TEXT_DIRECTION)

object Grid {
    val SIDE = 16.dp
    val GAP = 8.dp
    val ROW = 56.dp
    val INSET = 4.dp
    val TEXT = 24.dp
    val GROUP = 16.dp
}

object Radii {
    val L = 20.dp
    val M = 16.dp
    val S = 12.dp
}

package app.ftl.mppbuilder.ui

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ftl.mppbuilder.ColorStyle
import app.ftl.mppbuilder.DEFAULT_SEED
import app.ftl.mppbuilder.SEED_SYSTEM
import app.ftl.mppbuilder.ThemeMode
import app.ftl.mppbuilder.ThemeSettings
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

private const val TEAL_HUE = 165f

private class Hsl(val h: Float, val s: Float, val l: Float)

private fun toHsl(c: Color): Hsl {
    val r = c.red
    val g = c.green
    val b = c.blue
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val l = (mx + mn) / 2f
    val d = mx - mn
    if (d < 1e-6f) return Hsl(0f, 0f, l)
    val s = d / (1f - abs(2f * l - 1f))
    val sector = when (mx) {
        r -> (g - b) / d + (if (g < b) 6f else 0f)
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    }
    return Hsl(sector * 60f, s.coerceIn(0f, 1f), l)
}

private fun hslToRgb(h: Float, s: Float, l: Float): FloatArray {
    val c = (1f - abs(2f * l - 1f)) * s
    val hp = ((h % 360f) + 360f) % 360f / 60f
    val x = c * (1f - abs(hp % 2f - 1f))
    val r1: Float
    val g1: Float
    val b1: Float
    when {
        hp < 1f -> { r1 = c; g1 = x; b1 = 0f }
        hp < 2f -> { r1 = x; g1 = c; b1 = 0f }
        hp < 3f -> { r1 = 0f; g1 = c; b1 = x }
        hp < 4f -> { r1 = 0f; g1 = x; b1 = c }
        hp < 5f -> { r1 = x; g1 = 0f; b1 = c }
        else -> { r1 = c; g1 = 0f; b1 = x }
    }
    val m = l - c / 2f
    return floatArrayOf(r1 + m, g1 + m, b1 + m)
}

private fun lin(v: Float): Float {
    val c = v.coerceIn(0f, 1f)
    return if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
}

private fun toneOf(rgb: FloatArray): Float {
    val y = 0.2126f * lin(rgb[0]) + 0.7152f * lin(rgb[1]) + 0.0722f * lin(rgb[2])
    return if (y <= 216f / 24389f) y * 24389f / 27f else 116f * y.pow(1f / 3f) - 16f
}

private fun toneColor(h: Float, s: Float, tone: Float): Color {
    if (tone <= 0f) return Color.Black
    if (tone >= 100f) return Color.White
    var lo = 0f
    var hi = 1f
    var rgb = hslToRgb(h, s, 0.5f)
    repeat(20) {
        val mid = (lo + hi) / 2f
        rgb = hslToRgb(h, s, mid)
        if (toneOf(rgb) < tone) lo = mid else hi = mid
    }
    return Color(rgb[0].coerceIn(0f, 1f), rgb[1].coerceIn(0f, 1f), rgb[2].coerceIn(0f, 1f))
}

internal fun makeScheme(seed: Color, style: ColorStyle, dark: Boolean, black: Boolean): ColorScheme {
    val hsl = toHsl(seed)
    val h = hsl.h
    val mult = when (style) {
        ColorStyle.Vivid -> 1f
        ColorStyle.Standard -> 0.8f
        ColorStyle.Soft -> 0.5f
        ColorStyle.Mono -> 0f
    }
    val mono = style == ColorStyle.Mono
    val sp = (hsl.s * mult).coerceIn(0f, 1f)
    val sn = if (mono) 0f else (0.30f * sp).coerceAtMost(0.28f)
    val sv = if (mono) 0f else (0.42f * sp).coerceAtMost(0.36f)
    val ss = sp * 0.35f
    val st = if (mono) 0.1f else 0.55f

    fun p(tone: Float) = toneColor(h, sp, tone)
    fun pc(tone: Float) = toneColor(h, sp * 0.9f, tone)
    fun sec(tone: Float) = toneColor(h, ss, tone)
    fun ter(tone: Float) = toneColor(TEAL_HUE, st, tone)
    fun n(tone: Float) = toneColor(h, sn, tone)
    fun nv(tone: Float) = toneColor(h, sv, tone)

    if (!dark) {
        return lightColorScheme(
            primary = p(40f),
            onPrimary = Color.White,
            primaryContainer = pc(90f),
            onPrimaryContainer = pc(10f),
            inversePrimary = p(80f),
            secondary = sec(40f),
            onSecondary = Color.White,
            secondaryContainer = sec(90f),
            onSecondaryContainer = sec(10f),
            tertiary = ter(38f),
            onTertiary = Color.White,
            tertiaryContainer = ter(90f),
            onTertiaryContainer = ter(10f),
            error = Color(0xFFBA1A1A),
            onError = Color.White,
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            background = n(98f),
            onBackground = n(10f),
            surface = n(98f),
            onSurface = n(10f),
            surfaceVariant = nv(90f),
            onSurfaceVariant = nv(30f),
            surfaceTint = p(40f),
            inverseSurface = n(20f),
            inverseOnSurface = n(95f),
            outline = nv(50f),
            outlineVariant = nv(80f),
            scrim = Color.Black,
            surfaceBright = n(98f),
            surfaceDim = n(87f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = n(96f),
            surfaceContainer = n(94f),
            surfaceContainerHigh = n(92f),
            surfaceContainerHighest = n(90f)
        )
    }

    val bg = if (black) Color.Black else n(6f)
    return darkColorScheme(
        primary = p(80f),
        onPrimary = p(20f),
        primaryContainer = pc(30f),
        onPrimaryContainer = pc(90f),
        inversePrimary = p(40f),
        secondary = sec(80f),
        onSecondary = sec(20f),
        secondaryContainer = sec(30f),
        onSecondaryContainer = sec(90f),
        tertiary = ter(80f),
        onTertiary = ter(20f),
        tertiaryContainer = ter(30f),
        onTertiaryContainer = ter(90f),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = bg,
        onBackground = n(90f),
        surface = bg,
        onSurface = n(90f),
        surfaceVariant = nv(30f),
        onSurfaceVariant = nv(80f),
        surfaceTint = p(80f),
        inverseSurface = n(90f),
        inverseOnSurface = n(20f),
        outline = nv(60f),
        outlineVariant = nv(30f),
        scrim = Color.Black,
        surfaceBright = n(24f),
        surfaceDim = bg,
        surfaceContainerLowest = if (black) Color.Black else n(4f),
        surfaceContainerLow = if (black) n(5f) else n(10f),
        surfaceContainer = if (black) n(8f) else n(12f),
        surfaceContainerHigh = if (black) n(12f) else n(17f),
        surfaceContainerHighest = if (black) n(16f) else n(22f)
    )
}

private fun systemSeed(ctx: Context, dark: Boolean): Color =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)).primary
    } else {
        Color(DEFAULT_SEED)
    }

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

private val BaseType = Typography()
private val AppType = BaseType.copy(
    headlineLarge = BaseType.headlineLarge.copy(fontWeight = FontWeight.Bold),
    headlineMedium = BaseType.headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = BaseType.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = BaseType.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    titleMedium = BaseType.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleSmall = BaseType.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = BaseType.labelLarge.copy(fontWeight = FontWeight.SemiBold)
)

@Composable
fun resolveDark(t: ThemeSettings): Boolean = when (t.mode) {
    ThemeMode.Auto -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTheme(t: ThemeSettings, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val base = LocalDensity.current
    val dark = resolveDark(t)
    val seed = if (t.seed == SEED_SYSTEM) systemSeed(ctx, dark) else Color(t.seed)
    val scheme = remember(seed, t.style, dark, t.pureBlack) { makeScheme(seed, t.style, dark, t.pureBlack) }
    val density = remember(base, t.customUi, t.uiScale, t.customText, t.textScale) {
        Density(
            density = base.density * (if (t.customUi) t.uiScale else 1f),
            fontScale = if (t.customText) t.textScale else base.fontScale
        )
    }
    CompositionLocalProvider(LocalDensity provides density) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            shapes = AppShapes,
            typography = AppType,
            content = content
        )
    }
}

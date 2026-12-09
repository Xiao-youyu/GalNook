package com.galnook.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.cbrt
import kotlin.math.sin
import kotlin.math.sqrt

/** 一套内置配色：一个 seed 生成整套 M3 角色色。 */
data class GalPalette(val name: String, val seed: Long, val hint: String)

/** 内置配色（关闭莫奈取色时使用，默认第一套抹茶绿）。 */
val GalPalettes = listOf(
    GalPalette("抹茶绿", 0xFF7C9A5B, "默认"),
    GalPalette("樱花粉", 0xFFD986A6, "柔和"),
    GalPalette("天青蓝", 0xFF6B9BD1, "清爽"),
    GalPalette("柊木紫", 0xFF9B7BC4, "内敛"),
    GalPalette("暖咖", 0xFFC08A5B, "复古"),
)

fun schemeForPalette(index: Int, dark: Boolean): ColorScheme =
    schemeForSeed(GalPalettes.getOrElse(index) { GalPalettes.first() }.seed, dark)

/**
 * 用 OKLCH 从 seed 生成 M3 的完整角色色。
 * 只取 seed 的色相与彩度，明度按 M3 的 tone 重新给，所以任何 seed 都不会出现灰掉或脏色。
 */
fun schemeForSeed(seed: Long, dark: Boolean): ColorScheme {
    val (hue, chroma) = seedOklch(seed)
    fun t(lightTone: Double, darkTone: Double, chromaScale: Double = 1.0, hueShift: Double = 0.0): Color =
        oklchColor(
            lightness = (if (dark) darkTone else lightTone) / 100.0,
            chroma = chroma * chromaScale,
            hue = hue + hueShift,
        )

    val primary = t(40.0, 80.0)
    val onPrimary = t(100.0, 20.0, 0.05)
    val primaryContainer = t(90.0, 30.0, 0.5)
    val onPrimaryContainer = t(10.0, 90.0, 0.5)
    val secondary = t(40.0, 80.0, 0.45)
    val onSecondary = t(100.0, 20.0, 0.05)
    val secondaryContainer = t(90.0, 30.0, 0.25)
    val onSecondaryContainer = t(10.0, 90.0, 0.25)
    val tertiary = t(40.0, 80.0, 0.6, 60.0)
    val onTertiary = t(100.0, 20.0, 0.05, 60.0)
    val tertiaryContainer = t(90.0, 30.0, 0.35, 60.0)
    val onTertiaryContainer = t(10.0, 90.0, 0.35, 60.0)

    val scheme = if (dark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            inversePrimary = t(40.0, 40.0, 0.9),
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            background = t(6.0, 6.0, 0.06),
            onBackground = t(10.0, 90.0, 0.1),
            surface = t(6.0, 6.0, 0.06),
            onSurface = t(10.0, 90.0, 0.1),
            surfaceVariant = t(30.0, 30.0, 0.14),
            onSurfaceVariant = t(80.0, 80.0, 0.14),
            surfaceTint = primary,
            inverseSurface = t(90.0, 90.0, 0.1),
            inverseOnSurface = t(20.0, 20.0, 0.1),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            outline = t(60.0, 60.0, 0.16),
            outlineVariant = t(30.0, 30.0, 0.12),
            scrim = Color.Black,
            surfaceBright = t(24.0, 24.0, 0.08),
            surfaceDim = t(6.0, 6.0, 0.06),
            surfaceContainer = t(12.0, 12.0, 0.08),
            surfaceContainerHigh = t(17.0, 17.0, 0.1),
            surfaceContainerHighest = t(22.0, 22.0, 0.12),
            surfaceContainerLow = t(10.0, 10.0, 0.07),
            surfaceContainerLowest = t(4.0, 4.0, 0.05),
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            inversePrimary = t(80.0, 80.0, 0.9),
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            background = t(98.0, 98.0, 0.06),
            onBackground = t(10.0, 10.0, 0.1),
            surface = t(98.0, 98.0, 0.06),
            onSurface = t(10.0, 10.0, 0.1),
            surfaceVariant = t(90.0, 90.0, 0.14),
            onSurfaceVariant = t(30.0, 30.0, 0.14),
            surfaceTint = primary,
            inverseSurface = t(20.0, 20.0, 0.1),
            inverseOnSurface = t(95.0, 95.0, 0.1),
            error = Color(0xFFBA1A1A),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            outline = t(50.0, 50.0, 0.16),
            outlineVariant = t(80.0, 80.0, 0.12),
            scrim = Color.Black,
            surfaceBright = t(98.0, 98.0, 0.06),
            surfaceDim = t(87.0, 87.0, 0.08),
            surfaceContainer = t(94.0, 94.0, 0.08),
            surfaceContainerHigh = t(92.0, 92.0, 0.1),
            surfaceContainerHighest = t(90.0, 90.0, 0.12),
            surfaceContainerLow = t(96.0, 96.0, 0.07),
            surfaceContainerLowest = t(100.0, 100.0, 0.04),
        )
    }
    return scheme
}

/** sRGB seed → (hue 角度, chroma)。 */
private fun seedOklch(seed: Long): Pair<Double, Double> {
    val r = srgbToLinear(((seed shr 16) and 0xFF).toDouble() / 255.0)
    val g = srgbToLinear(((seed shr 8) and 0xFF).toDouble() / 255.0)
    val b = srgbToLinear((seed and 0xFF).toDouble() / 255.0)
    val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
    val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
    val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
    val a = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
    val bb = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
    val hue = Math.toDegrees(atan2(bb, a)).let { if (it < 0) it + 360.0 else it }
    return hue to sqrt(a * a + bb * bb)
}

private fun oklchColor(lightness: Double, chroma: Double, hue: Double): Color {
    val rad = Math.toRadians(hue)
    val a = chroma * cos(rad)
    val b = chroma * sin(rad)
    val l1 = lightness + 0.3963377774 * a + 0.2158037573 * b
    val m1 = lightness - 0.1055613458 * a - 0.0638541728 * b
    val s1 = lightness - 0.0894841775 * a - 1.2914855480 * b
    val l = l1 * l1 * l1
    val m = m1 * m1 * m1
    val s = s1 * s1 * s1
    val r = 4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s
    val g = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s
    val bl = -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
    return Color(
        red = linearToSrgb(r).toFloat(),
        green = linearToSrgb(g).toFloat(),
        blue = linearToSrgb(bl).toFloat(),
        alpha = 1f,
    )
}

private fun srgbToLinear(c: Double): Double = if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)

private fun linearToSrgb(c: Double): Double {
    val v = c.coerceIn(0.0, 1.0)
    return if (v <= 0.0031308) v * 12.92 else 1.055 * Math.pow(v, 1.0 / 2.4) - 0.055
}

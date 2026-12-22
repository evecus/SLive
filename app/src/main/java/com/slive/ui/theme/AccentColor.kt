package com.slive.ui.theme

import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 内置主题色。
 *
 * 全部配色以青色方案为基准：其他主题色只在 OKLCH 色彩空间里替换色相，并保持每个色值的
 * 相对亮度不变，因此文字与底色的对比度和青色方案一致。新增颜色只需在此加一行。
 *
 * @param label 设置页显示的名称
 * @param hue OKLCH 色相角；null 表示基准色（青色），原样返回
 * @param chromaScale 强调色的饱和度系数（青色的可用饱和度偏低，其他色相适当提高）
 */
enum class AccentColor(val label: String, private val hue: Double?, private val chromaScale: Double) {
    CYAN("青色", null, 1.0),
    BLUE("蓝色", 258.0, 1.45),
    PURPLE("紫色", 300.0, 1.45),
    PINK("粉色", 355.0, 1.5),
    ORANGE("橙色", 52.0, 1.35),
    GREEN("绿色", 150.0, 1.25);

    /** 把青色系的 ARGB 色值换算为当前主题色，透明度保持不变。 */
    fun tintArgb(argb: Int): Int {
        val targetHue = hue ?: return argb
        val r = toLinear((argb shr 16) and 0xFF)
        val g = toLinear((argb shr 8) and 0xFF)
        val b = toLinear(argb and 0xFF)

        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        val labA = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
        val labB = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s

        val sourceChroma = hypot(labA, labB)
        // 背景、容器等淡色保持原饱和度，避免大面积底色过艳
        val chroma = if (sourceChroma > 0.05) sourceChroma * chromaScale else sourceChroma
        val targetLuminance = luminance(r, g, b)
        val radians = Math.toRadians(targetHue)

        // 二分查找明度，使换色后的相对亮度与原色一致
        var low = 0.0
        var high = 1.0
        var rgb = doubleArrayOf(0.0, 0.0, 0.0)
        repeat(24) {
            val mid = (low + high) / 2
            rgb = oklchToLinear(mid, chroma, radians)
            if (luminance(rgb[0], rgb[1], rgb[2]) < targetLuminance) low = mid else high = mid
        }
        return (argb and 0xFF000000.toInt()) or
            (toSrgb(rgb[0]) shl 16) or (toSrgb(rgb[1]) shl 8) or toSrgb(rgb[2])
    }

    companion object {
        fun fromName(name: String?): AccentColor = entries.firstOrNull { it.name == name } ?: CYAN
    }
}

private fun luminance(r: Double, g: Double, b: Double) = 0.2126 * r + 0.7152 * g + 0.0722 * b

private fun toLinear(channel: Int): Double {
    val v = channel / 255.0
    return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
}

private fun toSrgb(linear: Double): Int {
    val v = linear.coerceIn(0.0, 1.0)
    val encoded = if (v <= 0.0031308) v * 12.92 else 1.055 * v.pow(1 / 2.4) - 0.055
    return (encoded * 255).roundToInt()
}

/** OKLCH 转线性 sRGB；超出色域时逐步降低饱和度。 */
private fun oklchToLinear(lightness: Double, chroma: Double, hueRadians: Double): DoubleArray {
    var c = chroma
    while (true) {
        val a = c * cos(hueRadians)
        val b = c * sin(hueRadians)
        val l = (lightness + 0.3963377774 * a + 0.2158037573 * b).pow(3)
        val m = (lightness - 0.1055613458 * a - 0.0638541728 * b).pow(3)
        val s = (lightness - 0.0894841775 * a - 1.2914855480 * b).pow(3)
        val rgb = doubleArrayOf(
            4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.6956082300 * s,
        )
        if (c <= 0.001 || rgb.all { it >= -0.0005 && it <= 1.0005 }) return rgb
        c *= 0.95
    }
}

package com.r7studio.r7Playapp

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/** cubic-bezier(.22,1,.36,1) - the easing used all over the original design */
val R7Ease = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

class R7Colors(
    val bg: Color, val bg2: Color, val card: Color, val tx: Color, val mu: Color, val bd: Color,
    val p: Color, val hi: Color, val on: Color, val navOn: Color, val dark: Boolean
)

val DarkColors = R7Colors(
    bg = Color(0xFF060D13), bg2 = Color(0xFF0C1620), card = Color(0xFF122030),
    tx = Color(0xFFEEF8FF), mu = Color(0xFF8FB0C6), bd = Color(0x1AEEF8FF),
    p = Color(0xFF03A9F4), hi = Color(0xFFFF4D6D), on = Color(0xFF02202F),
    navOn = Color(0xFF03A9F4), dark = true
)

val LightColors = R7Colors(
    bg = Color(0xFFF0F9FE), bg2 = Color(0xFFFFFFFF), card = Color(0xFFFFFFFF),
    tx = Color(0xFF08283A), mu = Color(0xFF5A7F94), bd = Color(0x1F036496),
    p = Color(0xFF03A9F4), hi = Color(0xFFFF4D6D), on = Color(0xFF02202F),
    navOn = Color(0xFF0288D1), dark = false
)

val LocalR7 = staticCompositionLocalOf { DarkColors }

private fun hexColor(s: String): Color? = try {
    if (s.isEmpty()) null else Color(android.graphics.Color.parseColor(s))
} catch (e: Exception) {
    null
}

class R7Font(val family: FontFamily, val weight: FontWeight)

/**
 * Poppins (body) and Fredoka (headings) are loaded from assets/fonts when present.
 * If a font file is missing the app falls back to the system font, so it never crashes.
 */
object R7Fonts {
    var regular = R7Font(FontFamily.SansSerif, FontWeight.Normal)
    var medium = R7Font(FontFamily.SansSerif, FontWeight.Medium)
    var semi = R7Font(FontFamily.SansSerif, FontWeight.SemiBold)
    var fredoka = R7Font(FontFamily.SansSerif, FontWeight.Bold)

    fun load(ctx: Context) {
        regular = file(ctx, "fonts/Poppins-Regular.ttf", FontWeight.Normal)
        medium = file(ctx, "fonts/Poppins-Medium.ttf", FontWeight.Medium)
        semi = file(ctx, "fonts/Poppins-SemiBold.ttf", FontWeight.SemiBold)
        fredoka = fredokaFont(ctx)
    }

    private fun file(ctx: Context, path: String, fallback: FontWeight): R7Font {
        return try {
            val tf = Typeface.createFromAsset(ctx.assets, path)
            R7Font(FontFamily(tf), FontWeight.Normal)
        } catch (e: Exception) {
            R7Font(FontFamily.SansSerif, fallback)
        }
    }

    private fun fredokaFont(ctx: Context): R7Font {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                val tf = Typeface.Builder(ctx.assets, "fonts/Fredoka.ttf")
                    .setFontVariationSettings("'wght' 700")
                    .build()
                if (tf != null) return R7Font(FontFamily(tf), FontWeight.Normal)
            }
        } catch (e: Exception) {
        }
        return R7Font(FontFamily.SansSerif, FontWeight.Bold)
    }
}

/** the accent colours the player can pick in Settings */
val ACCENTS = linkedMapOf(
    "blue" to Color(0xFF03A9F4), "cherry" to Color(0xFFD2143A), "yellow" to Color(0xFFF5B800),
    "black" to Color(0xFF151515), "pink" to Color(0xFFE91E8C), "orange" to Color(0xFFF57C00),
    "green" to Color(0xFF1FA855)
)

fun paletteFor(accent: String, dark: Boolean): R7Colors {
    val base = if (dark) DarkColors else LightColors
    val picked = ACCENTS[accent]
    if (accent == "blue" || picked == null) return base
    fun mix(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)
    // black buttons would vanish on a dark screen, so dark mode uses light grey for "black"
    val p = if (dark && accent == "black") Color(0xFFD9DEE3) else picked
    val on = if (p.luminance() > 0.25f) Color(0xFF141414) else Color.White
    return if (dark) {
        val night = Color(0xFF080808)
        R7Colors(
            bg = mix(night, p, 0.06f), bg2 = mix(night, p, 0.10f), card = mix(night, p, 0.15f),
            tx = Color(0xFFF6F6F6), mu = mix(Color(0xFFA6A6A6), p, 0.25f), bd = p.copy(alpha = 0.18f),
            p = p, hi = base.hi, on = on, navOn = mix(p, Color.White, 0.15f), dark = true
        )
    } else {
        R7Colors(
            bg = mix(Color.White, p, 0.07f), bg2 = Color.White, card = Color.White,
            tx = mix(Color(0xFF141414), p, 0.15f), mu = mix(Color(0xFF666666), p, 0.20f), bd = p.copy(alpha = 0.18f),
            p = p, hi = base.hi, on = on, navOn = mix(p, Color.Black, if (accent == "yellow") 0.40f else 0.10f), dark = false
        )
    }
}

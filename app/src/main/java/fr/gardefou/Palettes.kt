package fr.gardefou

import android.content.Context
import android.content.res.Configuration
import android.os.Build

/** Couleurs du clavier : Material You (couleurs du fond d'écran) sur Android 12+, sinon gris neutres. */
object Palettes {

    fun isDark(ctx: Context): Boolean =
        (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    fun forContext(ctx: Context): KeyboardView.Colors {
        val dark = isDark(ctx)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            fun c(id: Int) = ctx.getColor(id)
            return if (dark) KeyboardView.Colors(
                background = c(android.R.color.system_neutral1_900),
                key = c(android.R.color.system_neutral1_800),
                function = c(android.R.color.system_neutral2_700),
                text = c(android.R.color.system_neutral1_50),
                hint = c(android.R.color.system_neutral2_300),
                accent = c(android.R.color.system_accent1_200),
                onAccent = c(android.R.color.system_accent1_900),
                pressed = c(android.R.color.system_neutral1_600),
                shadow = 0,
                popup = c(android.R.color.system_neutral1_700),
            ) else KeyboardView.Colors(
                background = c(android.R.color.system_neutral1_100),
                key = c(android.R.color.system_neutral1_10),
                function = c(android.R.color.system_accent2_100),
                text = c(android.R.color.system_neutral1_900),
                hint = c(android.R.color.system_neutral2_500),
                accent = c(android.R.color.system_accent1_600),
                onAccent = c(android.R.color.system_accent1_0),
                pressed = c(android.R.color.system_neutral1_200),
                shadow = 0x22000000,
                popup = c(android.R.color.system_neutral1_10),
            )
        }
        return fallback(dark)
    }

    fun fallback(dark: Boolean): KeyboardView.Colors = if (dark) KeyboardView.Colors(
        background = 0xFF1F1F1F.toInt(), key = 0xFF3C4043.toInt(), function = 0xFF2D2E31.toInt(),
        text = 0xFFE8EAED.toInt(), hint = 0xFF9AA0A6.toInt(), accent = 0xFF8AB4F8.toInt(),
        onAccent = 0xFF202124.toInt(), pressed = 0xFF5F6368.toInt(), shadow = 0, popup = 0xFF4A4D51.toInt(),
    ) else KeyboardView.Colors(
        background = 0xFFE8EAED.toInt(), key = 0xFFFFFFFF.toInt(), function = 0xFFCBD0D6.toInt(),
        text = 0xFF202124.toInt(), hint = 0xFF5F6368.toInt(), accent = 0xFF1A73E8.toInt(),
        onAccent = 0xFFFFFFFF.toInt(), pressed = 0xFFBDC1C6.toInt(), shadow = 0x22000000, popup = 0xFFFFFFFF.toInt(),
    )
}

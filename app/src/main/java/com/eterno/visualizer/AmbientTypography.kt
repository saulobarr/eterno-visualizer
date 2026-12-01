package com.eterno.visualizer

import android.content.res.AssetManager
import android.graphics.Typeface

/**
 * Typefaces bundled with the Ambient Studio (SIL OFL 1.1, see THIRD_PARTY_NOTICES.md)
 * plus the system faces. [weight] selects the instance of variable fonts.
 */
internal enum class AmbientTypeface(val label: String, val asset: String?, val weight: Int = 400, val system: String? = null) {
    SYSTEM_SERIF("Serif do sistema", null, system = "serif"),
    SYSTEM_SANS("Sans do sistema", null, system = "sans-serif-medium"),
    PLAYFAIR("Playfair Display", "playfair_display.ttf", 700),
    PLAYFAIR_REGULAR("Playfair Display Regular", "playfair_display.ttf", 450),
    CINZEL("Cinzel", "cinzel.ttf", 600),
    CINZEL_DECORATIVE("Cinzel Decorative", "cinzel_decorative_bold.ttf"),
    CORMORANT("Cormorant Garamond", "cormorant_garamond.ttf", 600),
    CORMORANT_LIGHT("Cormorant Garamond Light", "cormorant_garamond.ttf", 400),
    GREAT_VIBES("Great Vibes", "great_vibes.ttf"),
    DM_SERIF("DM Serif Display", "dm_serif_display.ttf"),
    ABRIL("Abril Fatface", "abril_fatface.ttf"),
    OSWALD("Oswald", "oswald.ttf", 500),
    OSWALD_LIGHT("Oswald Light", "oswald.ttf", 300),
    BASKERVILLE("Libre Baskerville", "libre_baskerville.ttf", 400),
    BASKERVILLE_BOLD("Libre Baskerville Bold", "libre_baskerville.ttf", 700),
    BERKSHIRE("Berkshire Swash", "berkshire_swash.ttf"),
    BODONI("Bodoni Moda", "bodoni_moda.ttf", 600);

    companion object {
        private val cache = HashMap<AmbientTypeface, Typeface>()
        /** Loads (once) the Android typeface; falls back to the system serif on any error. */
        @Synchronized fun load(assets: AssetManager?, face: AmbientTypeface): Typeface = cache.getOrPut(face) {
            val asset = face.asset
            if (asset == null || assets == null) Typeface.create(face.system ?: "serif", if (face == SYSTEM_SERIF) Typeface.BOLD else Typeface.NORMAL)
            else runCatching {
                Typeface.Builder(assets, "ambient/fonts/$asset").setFontVariationSettings("'wght' ${face.weight}").build()
            }.getOrNull() ?: Typeface.create("serif", Typeface.BOLD)
        }
    }
}

internal enum class AmbientNumberStyle(val label: String) {
    ZERO_PAD("01"), PLAIN("1."), ROMAN("I."), DASH("—"), NONE("Sem número");
    fun prefix(n: Int): String = when (this) {
        ZERO_PAD -> "%02d  ".format(n)
        PLAIN -> "$n.  "
        ROMAN -> roman(n) + ".  "
        DASH -> "—  "
        NONE -> ""
    }
    companion object {
        fun roman(n: Int): String {
            if (n <= 0 || n >= 4000) return n.toString()
            val v = intArrayOf(1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1)
            val s = arrayOf("M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I")
            var x = n; val b = StringBuilder()
            for (i in v.indices) while (x >= v[i]) { b.append(s[i]); x -= v[i] }
            return b.toString()
        }
    }
}

internal enum class AmbientDivider(val label: String) {
    LINE("Linha"), DOUBLE("Linha dupla"), ORNAMENT("Ornamento"), DOTS("Pontos"), NONE("Sem divisor")
}

/**
 * Typographic looks that can be applied to ANY template (they change only the
 * text styling, never the scene).
 */
internal enum class AmbientTypePreset(
    val label: String,
    val title: AmbientTypeface, val subtitle: AmbientTypeface, val list: AmbientTypeface,
    val titleTracking: Float, val subtitleTracking: Float,
    val glow: Float, val outline: Float, val shadow: Float,
    val divider: AmbientDivider, val numbers: AmbientNumberStyle, val titleScale: Float
) {
    EDITORIAL("Editorial clássico", AmbientTypeface.PLAYFAIR, AmbientTypeface.CINZEL, AmbientTypeface.BASKERVILLE,
        0f, .28f, .15f, 0f, .55f, AmbientDivider.ORNAMENT, AmbientNumberStyle.ZERO_PAD, 1f),
    SCRIPT("Caligrafia de cartão", AmbientTypeface.GREAT_VIBES, AmbientTypeface.CORMORANT, AmbientTypeface.CORMORANT,
        0f, .32f, .25f, 0f, .5f, AmbientDivider.ORNAMENT, AmbientNumberStyle.ROMAN, 1.12f),
    DECO("Art déco", AmbientTypeface.CINZEL_DECORATIVE, AmbientTypeface.OSWALD_LIGHT, AmbientTypeface.OSWALD_LIGHT,
        .04f, .45f, .1f, 0f, .4f, AmbientDivider.DOUBLE, AmbientNumberStyle.ZERO_PAD, .9f),
    POSTER("Pôster retrô", AmbientTypeface.ABRIL, AmbientTypeface.OSWALD, AmbientTypeface.BASKERVILLE,
        .01f, .35f, 0f, .35f, .7f, AmbientDivider.DOTS, AmbientNumberStyle.ZERO_PAD, 1f),
    LUXE("Luxo moderno", AmbientTypeface.BODONI, AmbientTypeface.CINZEL, AmbientTypeface.CORMORANT,
        .02f, .4f, .2f, 0f, .45f, AmbientDivider.LINE, AmbientNumberStyle.PLAIN, 1f),
    STORYBOOK("Livro de histórias", AmbientTypeface.BERKSHIRE, AmbientTypeface.CORMORANT, AmbientTypeface.BASKERVILLE,
        0f, .25f, .2f, 0f, .6f, AmbientDivider.ORNAMENT, AmbientNumberStyle.ZERO_PAD, 1f),
    VINTAGE_SERIF("Serifa vintage", AmbientTypeface.DM_SERIF, AmbientTypeface.CORMORANT_LIGHT, AmbientTypeface.CORMORANT,
        0f, .3f, .1f, 0f, .5f, AmbientDivider.DOTS, AmbientNumberStyle.DASH, 1.05f);

    fun applyTo(c: AmbientConfig): AmbientConfig = c.copy(
        titleFont = title, subtitleFont = subtitle, listFont = list, titleTracking = titleTracking,
        subtitleTracking = subtitleTracking, titleGlow = glow, titleOutline = outline, titleShadow = shadow,
        divider = divider, numberStyle = numbers, titleScale = titleScale, autoNumber = numbers != AmbientNumberStyle.NONE
    )
}

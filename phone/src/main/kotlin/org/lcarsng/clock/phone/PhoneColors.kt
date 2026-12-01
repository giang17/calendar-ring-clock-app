package org.lcarsng.clock.phone

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import org.lcarsng.clock.face.CardBackground

/**
 * Farben der Handy-App und des Widgets: card = Fläche der Kästen und Knöpfe (und der Uhr), outer =
 * Grund des Bildschirms um die Kästen, line = Linie der Rahmen, accent = Ziffern, Zeiten und Knöpfe.
 * Zeiger und Kalenderfarben gehören nicht dazu, sie bleiben.
 *
 * Aus dem Hintergrundbild (Material You) wie das Widget, hell oder dunkel wie das System:
 * - dunkel (seit 01.12.2026, Wahl des Users, Variante D der Matrix docs/theme/2026-12-01_handy-app-farben.png
 *   im privaten Repo): Kästen system_accent2_800, Grund eine Stufe dunkler (900), Akzent accent1_200;
 * - hell (seit 01.12.2026, Variante B der Matrix docs/theme/2026-12-01_handy-app-hell-varianten.png):
 *   Kästen system_accent2_50, Grund eine Stufe dunkler (100), Akzent accent1_600, Schrift neutral1_900;
 *   der Schritt in der Mitte im Akzent statt in der Farbe des Kalenders (Variante A der Matrix
 *   docs/theme/2026-12-01_handy-schritt-schrift-varianten.png, helle Kalenderfarben gingen unter).
 * Die Tonstufen von system_accent* sind fest (50 ≈ Ton 95, 900 ≈ Ton 10), darum die Wahl nach dem Modus.
 */
data class PhoneColors(
    val card: Color,
    val outer: Color,
    val line: Color,
    val accent: Color,
    /** Titel und Text. */
    val text: Color = Color(0xFFFEFEFE),
    /** Schrift und Knopf auf gefüllten Flächen im Akzent (gewählte Ansicht, Schalter an). */
    val onAccent: Color = Color.Black,
    /** Helle Fläche: dunkle Symbole in Status- und Navigationsleiste. */
    val light: Boolean = false,
    /** Schrift in einer Kalenderfarbe (Schritt in der Mitte), ClockPalette.markInk. */
    val ink: (Color) -> Color = { it },
) {
    companion object {
        /**
         * Fest wie im Web (bis 30.11.2026 die Farben der App): --lcars-card-bg, die Linie
         * --lcars-box-border-color im Standardkontrast (40 % --lcars-blue auf --lcars-space),
         * Hellblau wie der Rahmen der Uhr.
         */
        val Fixed = PhoneColors(CardBackground, CardBackground, Color(0xFF234F82), Color(0xFFA7D4FF))

        /**
         * Die Farben aus dem Hintergrundbild für den Modus des Systems. variant nur für Vergleiche im
         * Debug-Build: fixed = Navy wie bis 30.11.2026, surface, accent (dunkel, B und C der ersten
         * Matrix), dark und light unabhängig vom Modus, lightA, lightC (hell, A und C der zweiten).
         */
        fun of(context: Context, variant: String? = null): PhoneColors {
            fun system(id: Int) = Color(context.getColor(id))
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            val light = PhoneColors(
                card = system(android.R.color.system_accent2_50),
                outer = system(android.R.color.system_accent2_100),
                line = system(android.R.color.system_accent2_200),
                accent = system(android.R.color.system_accent1_600),
                text = system(android.R.color.system_neutral1_900),
                onAccent = system(android.R.color.system_accent1_0),
                light = true,
            ).let { it.copy(ink = { _ -> it.accent }) }
            val surface = Fixed.copy(
                card = system(android.R.color.system_accent2_800),
                outer = system(android.R.color.system_accent2_800),
                line = system(android.R.color.system_accent2_700),
            )
            val accent = surface.copy(accent = system(android.R.color.system_accent1_200))
            val dark = accent.copy(outer = system(android.R.color.system_accent2_900))
            return when (variant) {
                "fixed" -> Fixed
                "surface" -> surface
                "accent" -> accent
                "dark" -> dark
                "light" -> light
                "lightA" -> light.copy(outer = light.card)
                "lightC" -> light.copy(card = system(android.R.color.system_neutral1_10))
                else -> if (night) dark else light
            }
        }

        /**
         * Nur Debug, für die Matrix der Schrift in der Mitte (01.12.2026): mark = Farbe des Kalenders
         * (dunkel die Vorgabe), accent = Akzent (hell die Vorgabe), text = Schrift, deep = Farbe des
         * Kalenders, dunkler.
         */
        fun ink(colors: PhoneColors, name: String?): (Color) -> Color = when (name) {
            "accent" -> { _ -> colors.accent }
            "text" -> { _ -> colors.text }
            "deep" -> { c -> androidx.compose.ui.graphics.lerp(c, Color.Black, 0.45f) }
            "mark" -> { c -> c }
            else -> colors.ink
        }
    }
}

/** Die Farben der App für alle Bildschirme (MainActivity setzt sie). */
val LocalPhoneColors = staticCompositionLocalOf { PhoneColors.Fixed }

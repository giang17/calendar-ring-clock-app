package org.lcarsng.clock.phone

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import org.lcarsng.clock.face.CardBackground

/**
 * Farben der Handy-App und des Widgets: card = Fläche der Kästen und Knöpfe (und der Uhr), outer =
 * Grund des Bildschirms um die Kästen, line = Linie der Rahmen, accent = Ziffern, Zeiten und Knöpfe.
 * Zeiger und Kalenderfarben gehören nicht dazu, sie bleiben.
 *
 * Seit 01.12.2026 aus dem Hintergrundbild (Material You) wie das Widget: Wahl des Users, Variante D
 * der Matrix docs/theme/2026-12-01_handy-app-farben.png im privaten Repo (A Navy wie bis dahin,
 * B nur die Fläche, C Fläche und Akzent ohne dunkleren Grund). Die Tonstufen von system_accent* sind
 * fest (800 ≈ Ton 20, 900 ≈ Ton 10), die Fläche bleibt also auch im hellen Modus dunkel.
 */
data class PhoneColors(val card: Color, val outer: Color, val line: Color, val accent: Color) {
    companion object {
        /**
         * Fest wie im Web (bis 30.11.2026 die Farben der App): --lcars-card-bg, die Linie
         * --lcars-box-border-color im Standardkontrast (40 % --lcars-blue auf --lcars-space),
         * Hellblau wie der Rahmen der Uhr.
         */
        val Fixed = PhoneColors(CardBackground, CardBackground, Color(0xFF234F82), Color(0xFFA7D4FF))

        /**
         * Die Farben aus dem Hintergrundbild (Variante D). variant nur für Vergleiche im Debug-Build:
         * fixed = Navy wie bis 30.11.2026, surface = nur die Fläche, accent = ohne dunkleren Grund.
         */
        fun of(context: Context, variant: String? = null): PhoneColors {
            fun system(id: Int) = Color(context.getColor(id))
            val surface = Fixed.copy(
                card = system(android.R.color.system_accent2_800),
                outer = system(android.R.color.system_accent2_800),
                line = system(android.R.color.system_accent2_700),
            )
            val accent = surface.copy(accent = system(android.R.color.system_accent1_200))
            return when (variant) {
                "fixed" -> Fixed
                "surface" -> surface
                "accent" -> accent
                else -> accent.copy(outer = system(android.R.color.system_accent2_900))
            }
        }
    }
}

/** Die Farben der App für alle Bildschirme (MainActivity setzt sie). */
val LocalPhoneColors = staticCompositionLocalOf { PhoneColors.Fixed }

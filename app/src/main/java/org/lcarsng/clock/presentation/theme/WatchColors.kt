package org.lcarsng.clock.presentation.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import org.lcarsng.clock.face.CardBackground

/**
 * Farben der Uhr (App und Widget „Coming up“): background = Grund, frame = Rahmen, Ziffern und
 * Zeiten. Zeiger und Kalenderfarben gehören nicht dazu, sie bleiben; der Ruhemodus bleibt schwarz.
 *
 * Aus dem Farbthema der Uhr (Material You, auf Wear OS am Zifferblatt gewählt) wie die Handy-App
 * (PhoneColors) seit 03.12.2026, Wahl des Users: Variante C der Matrix
 * docs/theme/2026-12-03_uhr-dynamische-farben.png im privaten Repo — Grund system_accent2_900
 * (eine Stufe dunkler als die Kästen am Handy, nur leicht getönt), Rahmen system_accent1_200 wie
 * der Akzent am Handy. Bis dahin fest Navy (CardBackground) und Hellblau wie im Web.
 */
data class WatchColors(val background: Color, val frame: Color) {
    companion object {
        /** Fest wie im Web (bis 02.12.2026 die Farben der Uhr). */
        val Fixed = WatchColors(CardBackground, Color(0xFFA7D4FF))

        /**
         * Die Farben aus dem Farbthema. variant nur für Vergleiche im Debug-Build: fixed = Navy wie
         * bis 02.12.2026, phone = Grund accent2_800 wie die Kästen am Handy, black = schwarz (B, A
         * und D der Matrix). neutral1_900 ergab auf der Pixel Watch 5 dieselben Pixel wie C.
         */
        fun of(context: Context, variant: String? = null): WatchColors {
            fun system(id: Int) = Color(context.getColor(id))
            val frame = system(android.R.color.system_accent1_200)
            return when (variant) {
                "fixed" -> Fixed
                "phone" -> WatchColors(system(android.R.color.system_accent2_800), frame)
                "black" -> WatchColors(Color.Black, frame)
                else -> WatchColors(system(android.R.color.system_accent2_900), frame)
            }
        }
    }
}

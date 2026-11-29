package org.lcarsng.clock.face

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser

/**
 * Marke der Uhr an der Stelle, wo eine klassische Analoguhr ihren Namen trägt: oben zwischen
 * Mitte und „12“ (Wunsch des Users 27.11.2026). Mit Marke steht die Uhrzeit unter dem
 * Mittelpunkt, über dem Kasten des Schritts.
 *
 * NONE: keine Marke, Uhrzeit oben (bisher). MARK: nur das Bildzeichen. MARK_TEXT: Bildzeichen
 * mit kleinem Schriftzug „LCARS-NG“ darunter.
 */
enum class ClockLogo { NONE, MARK, MARK_TEXT }

/**
 * Farbe der Marke. BLUE: die Blautöne des Themes (lcars-ng-logo-v.svg), Schriftzug in der Farbe
 * der Ziffern. WHITE: alle Flächen weiß wie lcars-ng-logo-v-white-gaps.svg, Schriftzug weiß.
 * WHITE_SHADED: weiß, die Flächen so abgestuft hell wie im blauen Logo (Tiefe bleibt).
 */
enum class LogoTone { BLUE, WHITE, WHITE_SHADED }

/**
 * Das Bildzeichen von LCARS-NG: Ikosaeder als Schlegel-Diagramm, flach, sechs Flächen, ein V um
 * den Würfel, die Kanten als Fugen. Pfade und Farben 1:1 aus dem Theme
 * (lcars-ng.org/web/themes/custom/lcars_ng/lcars-ng-logo-v.svg, viewBox 0 0 77 72); ändert sich
 * das Logo dort, hier nachziehen.
 */
object LogoMark {
    /** Umriss der Flächen in Einheiten der viewBox (für Größe und Mitte). */
    const val LEFT = 3.041
    const val TOP = 4.422
    const val RIGHT = 73.959
    const val BOTTOM = 67.964
    const val WIDTH = RIGHT - LEFT
    const val HEIGHT = BOTTOM - TOP

    /** Schriftzug unter dem Bildzeichen (MARK_TEXT). */
    const val NAME = "LCARS-NG"

    /** Pfad, Farbe im blauen Logo, Deckkraft in WHITE_SHADED (hell wie das Blau). */
    private class Area(val d: String, val argb: Long, val shade: Float)

    private val source = listOf(
        Area("M39.7 67.964L73.959 4.422L50.173 22.422L50.032 33.874L39.7 40.439Z", 0xFF579DF9, 0.9f),
        Area("M37.3 67.964L37.3 40.439L26.968 33.874L26.827 22.422L3.041 4.422Z", 0xFF3786FF, 0.72f),
        Area("M46.313 33.394L41.744 31.35L35.256 31.35L30.687 33.394L38.5 38.358Z", 0xFF1F5BC4, 0.5f),
        Area("M47.663 31.369L47.771 22.518L39.7 17.998L39.7 24.819L42.79 29.189Z", 0xFF3786FF, 0.72f),
        Area("M29.229 22.518L29.337 31.369L34.21 29.189L37.3 24.819L37.3 17.998Z", 0xFF579DF9, 0.9f),
        Area("M37.318 28.95L39.682 28.95L38.5 27.279Z", 0xFFA7D4FF, 1f),
    )

    private val paths: List<Path> by lazy { source.map { PathParser().parsePathString(it.d).toPath() } }

    /** Flächen als Pfade mit ihrer Farbe im gewählten Ton; white: Weiß der Palette. */
    fun areas(tone: LogoTone, white: Color): List<Pair<Path, Color>> = source.mapIndexed { i, area ->
        paths[i] to when (tone) {
            LogoTone.BLUE -> Color(area.argb)
            LogoTone.WHITE -> white
            LogoTone.WHITE_SHADED -> white.copy(alpha = white.alpha * area.shade)
        }
    }
}

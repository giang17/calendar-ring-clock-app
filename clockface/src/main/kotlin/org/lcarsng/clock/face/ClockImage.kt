package org.lcarsng.clock.face

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.util.Locale

/**
 * Die Uhr als Bild ohne Compose-Oberfläche, z. B. für das Widget am Handy (#3): dieselbe Zeichnung
 * wie ClockFace (drawClock), quadratisch mit size Pixeln. Die Schriften lädt der Resolver selbst
 * (Antonio aus den Ressourcen).
 */
object ClockImage {
    fun render(
        context: Context,
        size: Int,
        entries: List<Entry>,
        now: Long,
        view: ClockView = ClockView.HALF,
        palette: ClockPalette = ClockPalette(),
        dimPast: Boolean = true,
        fontScale: Float = 1f,
        showTime: Boolean = true,
        locale: Locale = Locale.getDefault(),
    ): Bitmap {
        val density = Density(context)
        val measurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr)
        val image = ImageBitmap(size, size)
        val centre = Clock.centre(entries, now, view, null, locale)
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), Size(size.toFloat(), size.toFloat())) {
            drawClock(
                measurer, centre, entries, now, view, null, palette, dimPast, fontScale, numerals = true,
                fontFamily = Antonio, selected = null, centreFrames = true, logo = ClockLogo.NONE, logoSize = 44.0,
                logoTone = LogoTone.BLUE, note = null, notePlace = NotePlace.STACK, showTime = showTime,
            )
        }
        return image.asAndroidBitmap()
    }
}

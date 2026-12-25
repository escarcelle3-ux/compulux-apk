package com.compulux.apk

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

/**
 * Transforme du texte (arabe, francais, melange) en image A4 noir & blanc,
 * prete a etre envoyee a l'imprimante en PCL raster.
 * Android gere la mise en forme de l'arabe (liaisons + droite-a-gauche).
 */
object PageRenderer {

    /** A4 en pixels a la resolution donnee (par defaut 200 ppp). */
    fun renderText(text: String, dpi: Int = 200): Bitmap {
        val w = (8.27 * dpi).toInt()      // largeur A4
        val h = (11.69 * dpi).toInt()     // hauteur A4
        val margin = (0.4 * dpi).toInt()  // marges

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = dpi * 0.16f          // ~11-12 pt
        }

        val contentWidth = w - 2 * margin
        val content = if (text.isBlank()) " " else text
        val layout = StaticLayout.Builder
            .obtain(content, 0, content.length, paint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build()

        canvas.save()
        canvas.translate(margin.toFloat(), margin.toFloat())
        layout.draw(canvas)
        canvas.restore()
        return bmp
    }
}

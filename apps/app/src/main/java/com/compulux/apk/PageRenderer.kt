package com.compulux.apk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.exifinterface.media.ExifInterface

/**
 * Transforme texte / PDF / photo en images A4 noir & blanc,
 * pretes a etre envoyees a l'imprimante en PCL raster.
 */
object PageRenderer {

    private fun a4Width(dpi: Int) = (8.27 * dpi).toInt()
    private fun a4Height(dpi: Int) = (11.69 * dpi).toInt()

    // ---------- TEXTE (multi-pages) ----------
    fun renderTextPages(text: String, dpi: Int = 200): List<Bitmap> {
        val w = a4Width(dpi)
        val h = a4Height(dpi)
        val margin = (0.4 * dpi).toInt()
        val contentW = w - 2 * margin
        val contentH = h - 2 * margin

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = dpi * 0.16f
        }
        val content = if (text.isBlank()) " " else text
        val layout = StaticLayout.Builder
            .obtain(content, 0, content.length, paint, contentW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build()

        val totalH = layout.height
        val pageCount = maxOf(1, Math.ceil(totalH.toDouble() / contentH).toInt())
        val pages = ArrayList<Bitmap>(pageCount)
        for (i in 0 until pageCount) {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.clipRect(margin, margin, w - margin, h - margin)
            canvas.translate(margin.toFloat(), (margin - i * contentH).toFloat())
            layout.draw(canvas)
            canvas.restore()
            pages.add(bmp)
        }
        return pages
    }

    // ---------- PDF (une image par page) ----------
    fun forEachPdfPage(context: Context, uri: Uri, dpi: Int = 200, action: (Bitmap) -> Unit): Int {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return 0
        var count = 0
        pfd.use {
            val renderer = PdfRenderer(it)
            val targetW = a4Width(dpi)
            for (i in 0 until renderer.pageCount) {
                val page = renderer.openPage(i)
                val scale = targetW.toFloat() / page.width
                val ph = maxOf(1, (page.height * scale).toInt())
                val bmp = Bitmap.createBitmap(targetW, ph, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                page.close()
                action(bmp)
                bmp.recycle()
                count++
            }
            renderer.close()
        }
        return count
    }

    // ---------- PHOTO (une page A4) ----------
    fun renderPhoto(context: Context, uri: Uri, dpi: Int = 200): Bitmap {
        val w = a4Width(dpi)
        val h = a4Height(dpi)
        val page = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(page)
        canvas.drawColor(Color.WHITE)

        val src = decodeSampled(context, uri, w, h) ?: return page
        val img = applyExif(context, uri, src)

        val margin = (0.3 * dpi).toInt()
        val availW = w - 2 * margin
        val availH = h - 2 * margin
        val scale = minOf(availW.toFloat() / img.width, availH.toFloat() / img.height)
        val dw = (img.width * scale).toInt()
        val dh = (img.height * scale).toInt()
        val left = (w - dw) / 2
        val top = (h - dh) / 2
        canvas.drawBitmap(img, null, Rect(left, top, left + dw, top + dh), Paint(Paint.FILTER_BITMAP_FLAG))

        if (img != src) src.recycle()
        img.recycle()
        return page
    }

    private fun decodeSampled(context: Context, uri: Uri, reqW: Int, reqH: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > reqW * 2 || bounds.outHeight / sample > reqH * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }

    private fun applyExif(context: Context, uri: Uri, bmp: Bitmap): Bitmap {
        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            else -> return bmp
        }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }
}

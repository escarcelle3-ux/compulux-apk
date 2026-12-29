package com.compulux.apk

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.print.PrintHelper
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Impression via le systeme d'Android (apercu + choix des pages + rendu correct).
 * L'app prepare le contenu, Android se charge de l'imprimante (service Mopria, etc.).
 */
object PrintJobs {

    /** Photo / image : passe directement l'URI au systeme (apercu + mise a l'echelle). */
    fun printImage(activity: Activity, uri: Uri) {
        val helper = PrintHelper(activity)
        helper.scaleMode = PrintHelper.SCALE_MODE_FIT
        helper.colorMode = PrintHelper.COLOR_MODE_COLOR
        helper.printBitmap("Compulux - Photo", uri)
    }

    /** PDF choisi par l'utilisateur : le systeme affiche l'apercu et le choix des pages. */
    fun printPdf(activity: Activity, uri: Uri, jobName: String = "Compulux - PDF") {
        val pm = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
        pm.print(jobName, PdfUriAdapter(activity, uri, jobName), null)
    }

    /** Texte libre (arabe/francais) : on genere un PDF propre, puis on l'imprime. */
    fun printText(activity: Activity, text: String, jobName: String = "Compulux - Texte") {
        val pdf = buildTextPdf(activity, if (text.isBlank()) " " else text)
        printPdf(activity, Uri.fromFile(pdf), jobName)
    }

    // --- Generation d'un PDF a partir de texte (gere l'arabe via StaticLayout) ---
    private fun buildTextPdf(context: Context, text: String): File {
        val pw = 595   // A4 en points (1/72")
        val ph = 842
        val margin = 40
        val contentW = pw - 2 * margin
        val contentH = ph - 2 * margin

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 12f
        }
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, contentW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build()

        val total = layout.height
        val pages = maxOf(1, Math.ceil(total.toDouble() / contentH).toInt())

        val doc = PdfDocument()
        for (i in 0 until pages) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, i + 1).create())
            val c = page.canvas
            c.drawColor(Color.WHITE)
            c.save()
            c.clipRect(margin, margin, pw - margin, ph - margin)
            c.translate(margin.toFloat(), (margin - i * contentH).toFloat())
            layout.draw(c)
            c.restore()
            doc.finishPage(page)
        }
        val f = File(context.cacheDir, "compulux_text.pdf")
        FileOutputStream(f).use { doc.writeTo(it) }
        doc.close()
        return f
    }

    // --- Adapter qui transmet un PDF (URI) au systeme d'impression ---
    private class PdfUriAdapter(
        private val context: Context,
        private val uri: Uri,
        private val jobName: String
    ) : PrintDocumentAdapter() {

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: android.os.Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled(); return
            }
            val pages = countPages()
            val info = PrintDocumentInfo.Builder("$jobName.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(pages)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            try {
                val input = if (uri.scheme == "file")
                    FileInputStream(uri.path)
                else
                    context.contentResolver.openInputStream(uri)
                input!!.use { ins ->
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        ins.copyTo(out)
                    }
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            }
        }

        private fun countPages(): Int {
            return try {
                val pfd = if (uri.scheme == "file")
                    ParcelFileDescriptor.open(File(uri.path!!), ParcelFileDescriptor.MODE_READ_ONLY)
                else
                    context.contentResolver.openFileDescriptor(uri, "r")
                if (pfd == null) return 1
                val renderer = PdfRenderer(pfd)
                val n = renderer.pageCount
                renderer.close()
                pfd.close()
                if (n < 1) 1 else n
            } catch (e: Exception) {
                1
            }
        }
    }
}

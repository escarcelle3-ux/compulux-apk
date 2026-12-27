package com.compulux.apk

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * Impression directe vers une imprimante USB-OTG.
 * Module 2b : impression IMAGE (PCL raster) -> gere arabe, francais, tout melange.
 */
class UsbPrinter(private val context: Context) {

    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager

    var device: UsbDevice? = null
        private set
    private var connection: UsbDeviceConnection? = null
    private var iface: UsbInterface? = null
    private var endpointOut: UsbEndpoint? = null

    companion object {
        const val ACTION_USB_PERMISSION = "com.compulux.apk.USB_PERMISSION"
        private const val USB_CLASS_PRINTER = 7
        private val ASCII: Charset = Charset.forName("US-ASCII")
    }

    fun findPrinter(): UsbDevice? {
        for (dev in usbManager.deviceList.values) {
            for (i in 0 until dev.interfaceCount) {
                if (dev.getInterface(i).interfaceClass == USB_CLASS_PRINTER) return dev
            }
        }
        for (dev in usbManager.deviceList.values) {
            for (i in 0 until dev.interfaceCount) {
                val intf = dev.getInterface(i)
                for (e in 0 until intf.endpointCount) {
                    val ep = intf.getEndpoint(e)
                    if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                        ep.direction == UsbConstants.USB_DIR_OUT
                    ) return dev
                }
            }
        }
        return null
    }

    fun hasPermission(dev: UsbDevice): Boolean = usbManager.hasPermission(dev)

    fun requestPermission(dev: UsbDevice) {
        val intent = Intent(ACTION_USB_PERMISSION).apply { setPackage(context.packageName) }
        val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val pi = PendingIntent.getBroadcast(context, 0, intent, flags)
        usbManager.requestPermission(dev, pi)
    }

    fun open(dev: UsbDevice): Boolean {
        for (i in 0 until dev.interfaceCount) {
            val intf = dev.getInterface(i)
            var out: UsbEndpoint? = null
            for (e in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(e)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                    ep.direction == UsbConstants.USB_DIR_OUT
                ) {
                    out = ep; break
                }
            }
            if (out != null) {
                val conn = usbManager.openDevice(dev) ?: return false
                if (!conn.claimInterface(intf, true)) {
                    conn.close(); continue
                }
                device = dev; connection = conn; iface = intf; endpointOut = out
                return true
            }
        }
        return false
    }

    fun isOpen(): Boolean = connection != null && endpointOut != null

    private fun write(data: ByteArray): Boolean {
        val conn = connection ?: return false
        val ep = endpointOut ?: return false
        var offset = 0
        val chunk = 16384
        while (offset < data.size) {
            val len = minOf(chunk, data.size - offset)
            val buf = data.copyOfRange(offset, offset + len)
            val sent = conn.bulkTransfer(ep, buf, buf.size, 7000)
            if (sent < 0) return false
            offset += if (sent > 0) sent else len
        }
        return true
    }

    /**
     * Imprime une image en PCL raster (1 bit/pixel, noir & blanc).
     * dpi doit correspondre a la resolution de rendu de l'image.
     */
    fun printBitmap(bitmap: Bitmap, dpi: Int = 200): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        val bytesPerRow = (w + 7) / 8
        val out = ByteArrayOutputStream(bytesPerRow * h + 1024)

        fun esc(s: String) = out.write(s.toByteArray(ASCII))

        esc("\u001BE")               // reset
        esc("\u001B&l0O")            // portrait
        esc("\u001B&l0L")            // desactive le saut de perforation (evite pages parasites)
        esc("\u001B&l0E")            // marge haute = 0
        esc("\u001B&a0H")            // position horizontale 0
        esc("\u001B*t${dpi}R")       // resolution raster
        esc("\u001B*r${w}S")         // largeur source du raster (en pixels) -- evite le charabia
        esc("\u001B*b0M")            // compression 0 (non compresse)
        esc("\u001B*r0A")            // debut graphiques raster (coin haut-gauche)

        val pixels = IntArray(w)
        val rowBuf = ByteArray(bytesPerRow)
        for (y in 0 until h) {
            bitmap.getPixels(pixels, 0, w, 0, y, w, 1)
            java.util.Arrays.fill(rowBuf, 0)
            for (x in 0 until w) {
                val c = pixels[x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val lum = (r * 30 + g * 59 + b * 11) / 100
                if (lum < 128) { // sombre -> point noir
                    val idx = x ushr 3
                    rowBuf[idx] = (rowBuf[idx].toInt() or (0x80 ushr (x and 7))).toByte()
                }
            }
            esc("\u001B*b${bytesPerRow}W")
            out.write(rowBuf)
        }

        esc("\u001B*rC")             // fin graphiques raster
        esc("\u000C")                // ejecte la page
        esc("\u001BE")               // reset
        return write(out.toByteArray())
    }

    fun close() {
        try { iface?.let { connection?.releaseInterface(it) } } catch (_: Exception) {}
        try { connection?.close() } catch (_: Exception) {}
        connection = null; iface = null; endpointOut = null; device = null
    }
}

package com.compulux.apk

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import java.nio.charset.Charset

/**
 * Impression directe vers une imprimante USB-OTG en PCL.
 * Module 2 : texte brut + page de test (police interne de l'imprimante).
 * Le PDF / image (raster) seront ajoutés au module suivant.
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
    }

    /** Cherche une imprimante USB branchée (classe imprimante, sinon 1er endpoint bulk OUT). */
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

    /** Ouvre la connexion et récupère l'endpoint de sortie. Retourne true si OK. */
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
            val sent = conn.bulkTransfer(ep, buf, buf.size, 5000)
            if (sent < 0) return false
            offset += if (sent > 0) sent else len
        }
        return true
    }

    /** Imprime du texte brut via PCL (police interne de l'imprimante). */
    fun printText(text: String): Boolean {
        val sb = StringBuilder()
        sb.append("\u001BE")             // reset
        sb.append("\u001B&l0O")          // orientation portrait
        sb.append("\u001B(s0p10h12v0s0b3T") // police fixe Courier approx
        val normalized = text.replace("\r\n", "\n").replace("\n", "\r\n")
        sb.append(normalized)
        sb.append("\u000C")              // form feed (éjecte la page)
        sb.append("\u001BE")             // reset
        return write(sb.toString().toByteArray(Charset.forName("ISO-8859-1")))
    }

    fun printTestPage(): Boolean {
        val txt = buildString {
            append("================================\r\n")
            append("     COMPULUX - IMPRESSION OTG\r\n")
            append("================================\r\n\r\n")
            append("Test d'impression reussi !\r\n\r\n")
            append("Imprimante : ")
            append(device?.productName ?: "USB")
            append("\r\n")
            append("Mode       : USB-OTG / PCL\r\n\r\n")
            append("Si vous lisez cette page,\r\n")
            append("votre imprimante est compatible\r\n")
            append("avec Compulux.\r\n")
        }
        return printText(txt)
    }

    fun close() {
        try { iface?.let { connection?.releaseInterface(it) } } catch (_: Exception) {}
        try { connection?.close() } catch (_: Exception) {}
        connection = null; iface = null; endpointOut = null; device = null
    }
}

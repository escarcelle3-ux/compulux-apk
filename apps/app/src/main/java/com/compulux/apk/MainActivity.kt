package com.compulux.apk

import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.compulux.apk.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var printer: UsbPrinter

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                UsbPrinter.ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    val dev = getDevice(intent)
                    if (granted && dev != null) {
                        if (printer.open(dev)) updateStatus()
                    } else {
                        Toast.makeText(this@MainActivity, "Permission USB refusee", Toast.LENGTH_SHORT).show()
                    }
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> refreshPrinter()
                UsbManager.ACTION_USB_DEVICE_DETACHED -> { printer.close(); updateStatus() }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getDevice(intent: Intent): UsbDevice? =
        if (Build.VERSION.SDK_INT >= 33)
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        else
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        printer = UsbPrinter(this)

        val filter = IntentFilter().apply {
            addAction(UsbPrinter.ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        if (Build.VERSION.SDK_INT >= 33)
            registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(usbReceiver, filter)

        binding.cardPdf.setOnClickListener { soon("PDF") }
        binding.cardPhoto.setOnClickListener { soon("Photo") }
        binding.cardText.setOnClickListener { promptText() }
        binding.btnPrint.setOnClickListener { printTest() }
    }

    override fun onResume() {
        super.onResume()
        refreshPrinter()
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(usbReceiver) } catch (_: Exception) {}
        printer.close()
    }

    private fun refreshPrinter() {
        if (printer.isOpen()) { updateStatus(); return }
        val dev = printer.findPrinter()
        if (dev == null) { updateStatus(); return }
        if (printer.hasPermission(dev)) {
            printer.open(dev); updateStatus()
        } else {
            printer.requestPermission(dev)
        }
    }

    private fun updateStatus() {
        if (printer.isOpen()) {
            val name = printer.device?.productName ?: "Imprimante USB"
            binding.tvStatus.text = "\u25CF $name \u00B7 OTG connectee"
            binding.tvStatus.setTextColor(0xFF5DCAA5.toInt())
        } else {
            binding.tvStatus.text = getString(R.string.printer_status)
            binding.tvStatus.setTextColor(0xFF8F9BB3.toInt())
        }
    }

    private fun printTest() {
        if (!printer.isOpen()) {
            Toast.makeText(this, "Branchez une imprimante en USB (OTG)", Toast.LENGTH_SHORT).show()
            refreshPrinter(); return
        }
        val ok = printer.printTestPage()
        Toast.makeText(this, if (ok) "Envoye a l'imprimante \u2713" else "Echec de l'envoi", Toast.LENGTH_SHORT).show()
    }

    private fun promptText() {
        if (!printer.isOpen()) {
            Toast.makeText(this, "Branchez une imprimante en USB (OTG)", Toast.LENGTH_SHORT).show()
            refreshPrinter(); return
        }
        val input = EditText(this).apply {
            hint = "Votre texte a imprimer\u2026"
            setLines(4)
        }
        AlertDialog.Builder(this)
            .setTitle("Texte a imprimer")
            .setView(input)
            .setPositiveButton("Imprimer") { _, _ ->
                val t = input.text.toString()
                if (t.isNotBlank()) {
                    val ok = printer.printText(t)
                    Toast.makeText(this, if (ok) "Envoye \u2713" else "Echec", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun soon(what: String) {
        Toast.makeText(this, "$what \u2014 module suivant", Toast.LENGTH_SHORT).show()
    }
}

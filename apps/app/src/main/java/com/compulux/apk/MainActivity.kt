package com.compulux.apk

import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.compulux.apk.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var printer: UsbPrinter

    private val pickPdf = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { printPdf(it) }
    }
    private val pickImage = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { printPhoto(it) }
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                UsbPrinter.ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    val dev = getDevice(intent)
                    if (granted && dev != null) {
                        if (printer.open(dev)) updateStatus()
                    } else {
                        toast("Permission USB refusee")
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

        // Licence : si non activee (ou essai expire), on renvoie vers l'ecran d'activation.
        if (!Licensing.isActivated(this)) {
            startActivity(Intent(this, ActivationActivity::class.java))
            finish()
            return
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        printer = UsbPrinter(this)

        // Banniere d'essai : affiche les jours restants si licence d'essai.
        val lic = Licensing.current(this)
        if (lic != null && lic.plan == "trial") {
            val d = Licensing.daysLeft(this, lic)
            binding.trialBanner.visibility = View.VISIBLE
            binding.tvTrial.text = "Version d'essai \u00B7 $d jour(s) restant(s)"
        } else {
            binding.trialBanner.visibility = View.GONE
        }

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

        binding.cardPdf.setOnClickListener {
            if (requireConnected()) pickPdf.launch(arrayOf("application/pdf"))
        }
        binding.cardPhoto.setOnClickListener {
            if (requireConnected()) pickImage.launch(arrayOf("image/*"))
        }
        binding.cardText.setOnClickListener { promptText() }
        binding.btnPrint.setOnClickListener { printTestPage() }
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

    private fun requireConnected(): Boolean {
        if (printer.isOpen()) return true
        toast("Branchez une imprimante en USB (OTG)")
        refreshPrinter()
        return false
    }

    // ---------- Impressions ----------

    private fun printPages(pages: List<Bitmap>): Boolean {
        var ok = pages.isNotEmpty()
        for (b in pages) {
            if (!printer.printBitmap(b, 200)) ok = false
            b.recycle()
        }
        return ok
    }

    private fun printTestPage() {
        if (!requireConnected()) return
        val name = printer.device?.productName ?: "USB"
        val txt = buildString {
            append("COMPULUX - Test d'impression OTG\n")
            append("--------------------------------\n\n")
            append("Francais : impression reussie.\n\n")
            append("\u0627\u0644\u0639\u0631\u0628\u064A\u0629 : \u062A\u0645\u062A \u0627\u0644\u0637\u0628\u0627\u0639\u0629 \u0628\u0646\u062C\u0627\u062D\n")
            append("\u0627\u062E\u062A\u0628\u0627\u0631 \u0627\u0644\u0637\u0628\u0627\u0639\u0629 \u0639\u0628\u0631 USB-OTG\n\n")
            append("--------------------------------\n")
            append("Imprimante : $name\n")
            append("Mode : USB-OTG / image (raster)\n")
        }
        toast("Impression en cours\u2026")
        Thread {
            val ok = printPages(PageRenderer.renderTextPages(txt, 200))
            runOnUiThread { toast(if (ok) "Envoye \u2713" else "Echec de l'envoi") }
        }.start()
    }

    private fun promptText() {
        if (!requireConnected()) return
        val input = EditText(this).apply {
            hint = "Votre texte a imprimer (arabe ou francais)\u2026"
            setLines(4)
        }
        AlertDialog.Builder(this)
            .setTitle("Texte a imprimer")
            .setView(input)
            .setPositiveButton("Imprimer") { _, _ ->
                val t = input.text.toString()
                if (t.isNotBlank()) {
                    toast("Impression en cours\u2026")
                    Thread {
                        val ok = printPages(PageRenderer.renderTextPages(t, 200))
                        runOnUiThread { toast(if (ok) "Envoye \u2713" else "Echec") }
                    }.start()
                }
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun printPdf(uri: Uri) {
        if (!requireConnected()) return
        toast("Lecture du PDF\u2026")
        Thread {
            var ok = true
            try {
                val n = PageRenderer.forEachPdfPage(this, uri, 200) { bmp ->
                    if (!printer.printBitmap(bmp, 200)) ok = false
                }
                if (n == 0) ok = false
                runOnUiThread { toast(if (ok) "PDF envoye ($n page(s)) \u2713" else "Echec impression PDF") }
            } catch (e: Exception) {
                runOnUiThread { toast("Erreur PDF : ${e.message}") }
            }
        }.start()
    }

    private fun printPhoto(uri: Uri) {
        if (!requireConnected()) return
        toast("Preparation de la photo\u2026")
        Thread {
            try {
                val bmp = PageRenderer.renderPhoto(this, uri, 200)
                val ok = printer.printBitmap(bmp, 200)
                bmp.recycle()
                runOnUiThread { toast(if (ok) "Photo envoyee \u2713" else "Echec impression photo") }
            } catch (e: Exception) {
                runOnUiThread { toast("Erreur photo : ${e.message}") }
            }
        }.start()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

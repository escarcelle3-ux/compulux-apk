package com.compulux.apk

import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import android.content.Intent
import com.compulux.apk.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val pickPdf = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { safePrint { PrintJobs.printPdf(this, it) } }
    }
    private val pickImage = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { safePrint { PrintJobs.printImage(this, it) } }
    }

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

        // Banniere d'essai : jours restants si licence d'essai.
        val lic = Licensing.current(this)
        if (lic != null && lic.plan == "trial") {
            val d = Licensing.daysLeft(this, lic)
            binding.trialBanner.visibility = View.VISIBLE
            binding.tvTrial.text = "Version d'essai \u00B7 $d jour(s) restant(s)"
        } else {
            binding.trialBanner.visibility = View.GONE
        }

        // Message d'aide dans le bandeau d'etat.
        binding.tvStatus.text = "Choisissez un document, puis votre imprimante"
        binding.tvStatus.setTextColor(0xFF8F9BB3.toInt())

        binding.cardPdf.setOnClickListener { pickPdf.launch(arrayOf("application/pdf")) }
        binding.cardPhoto.setOnClickListener { pickImage.launch(arrayOf("image/*")) }
        binding.cardText.setOnClickListener { promptText() }
        binding.btnPrint.setOnClickListener { printTestPage() }
    }

    private inline fun safePrint(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            Toast.makeText(this, "Erreur : ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun printTestPage() {
        val txt = buildString {
            append("COMPULUX - Test d'impression\n")
            append("--------------------------------\n\n")
            append("Francais : impression reussie.\n\n")
            append("\u0627\u0644\u0639\u0631\u0628\u064A\u0629 : \u062A\u0645\u062A \u0627\u0644\u0637\u0628\u0627\u0639\u0629 \u0628\u0646\u062C\u0627\u062D\n\n")
            append("--------------------------------\n")
            append("Compulux\n")
        }
        safePrint { PrintJobs.printText(this, txt, "Compulux - Test") }
    }

    private fun promptText() {
        val input = EditText(this).apply {
            hint = "Votre texte a imprimer (arabe ou francais)\u2026"
            setLines(4)
        }
        AlertDialog.Builder(this)
            .setTitle("Texte a imprimer")
            .setView(input)
            .setPositiveButton("Imprimer") { _, _ ->
                val t = input.text.toString()
                if (t.isNotBlank()) safePrint { PrintJobs.printText(this, t) }
            }
            .setNegativeButton("Annuler", null)
            .show()
    }
}

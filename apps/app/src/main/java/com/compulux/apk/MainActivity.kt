package com.compulux.apk

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.compulux.apk.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Base — les actions réelles (OTG, impression, licence) seront
        // branchées aux étapes suivantes.
        binding.cardPdf.setOnClickListener { notReady("PDF") }
        binding.cardText.setOnClickListener { notReady("Texte") }
        binding.cardPhoto.setOnClickListener { notReady("Photo") }
        binding.btnPrint.setOnClickListener { notReady("Impression") }
    }

    private fun notReady(what: String) {
        Toast.makeText(this, "$what — à venir (prochaine étape)", Toast.LENGTH_SHORT).show()
    }
}

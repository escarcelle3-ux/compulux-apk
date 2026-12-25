package com.compulux.apk

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.compulux.apk.databinding.ActivityActivationBinding

class ActivationActivity : AppCompatActivity() {

    private lateinit var binding: ActivityActivationBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityActivationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val code = Licensing.deviceCode(this)
        binding.tvDeviceCode.text = code

        binding.btnCopyId.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("ID Compulux", code))
            toast("ID copie")
        }

        binding.btnShareId.setOnClickListener {
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Mon ID Compulux : $code")
            }
            startActivity(Intent.createChooser(i, "Partager l'ID"))
        }

        binding.btnActivate.setOnClickListener {
            val key = binding.etLicense.text.toString()
            if (key.isBlank()) {
                showError("Collez votre cle de licence")
                return@setOnClickListener
            }
            when (val r = Licensing.activate(this, key)) {
                is Licensing.Result.Valid -> {
                    startActivity(Intent(this, MainActivity::class.java))
                    finish()
                }
                is Licensing.Result.Invalid -> showError(r.reason)
            }
        }
    }

    private fun showError(msg: String) {
        binding.tvError.text = msg
        binding.tvError.visibility = View.VISIBLE
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()
}

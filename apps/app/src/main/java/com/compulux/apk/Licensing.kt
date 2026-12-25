package com.compulux.apk

import android.content.Context
import android.provider.Settings
import android.util.Base64
import org.json.JSONObject
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/**
 * Licence verrouillee a l'appareil.
 * - L'app affiche un ID unique derive de l'appareil (meme modele = ID different).
 * - Une cle de licence signee (RSA) contient cet ID : elle ne marche que sur CE telephone.
 * - Essai : date d'expiration + anti-recul d'horloge.
 */
object Licensing {

    // Cle PUBLIQUE (verifie les licences). Publique = sans danger si visible.
    private const val PUBLIC_KEY_B64 =
        "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAvyFaTvs8lEX84vJYOZ6s3ntLWBF7AwkLDClGPIiYaTG0dO3u0mre8VKnoIwfgruClHfW/Vb0kDEQuH0tT1pjHUvL8kOfW6f6z8P2g0SZAc+iw5Bhxvlzsj44B91lF6phszn0NLKUYIPq0oyz0mjDm1ovwSSg5yPJ2JKztsQFQ0bm3x50prXcY29ZktNb/vt6zF8fGWXtEJyV8YGWPOdFxN5+f2hHtg3rc5JHyazbx6OTGdtLnrzaNc3XXVgfj8Z3SFkqN0U1jfZnSxMWffqtXLRtC1xvcXuekQ94/keeledZiLM1wbigrAOaSV3VYYO6xivrdfkrr6At/KwZDrU07QIDAQAB"

    private const val PREFS = "cpx_lic"
    private const val KEY_LICENSE = "license"
    private const val KEY_LASTDAY = "last_day"

    fun deviceCode(context: Context): String {
        val aid = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
        val h = MessageDigest.getInstance("SHA-256").digest("$aid|compulux".toByteArray())
        val hex = h.joinToString("") { "%02X".format(it) }.substring(0, 12)
        return "CPX-${hex.substring(0, 4)}-${hex.substring(4, 8)}-${hex.substring(8, 12)}"
    }

    sealed class Result {
        data class Valid(val plan: String, val expDay: Long, val name: String) : Result()
        data class Invalid(val reason: String) : Result()
    }

    private fun b64url(s: String): ByteArray =
        Base64.decode(s.trim(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    private fun todayEpochDay(): Long = System.currentTimeMillis() / 86_400_000L

    /** Verifie une cle de licence pour CE telephone (signature + ID + structure). */
    fun verify(context: Context, license: String): Result {
        val clean = license.trim().replace("\n", "").replace("\r", "").replace(" ", "")
        val parts = clean.split(".")
        if (parts.size != 2) return Result.Invalid("Format invalide")
        return try {
            val payloadBytes = b64url(parts[0])
            val sig = b64url(parts[1])

            val keyBytes = Base64.decode(PUBLIC_KEY_B64, Base64.DEFAULT)
            val pub = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(keyBytes))
            val verifier = Signature.getInstance("SHA256withRSA")
            verifier.initVerify(pub)
            verifier.update(payloadBytes)
            if (!verifier.verify(sig)) return Result.Invalid("Cle non authentique")

            val json = JSONObject(String(payloadBytes, Charsets.UTF_8))
            val id = json.optString("id")
            val plan = json.optString("plan", "full")
            val exp = json.optLong("exp", 0L)
            val name = json.optString("name", "")

            if (id != deviceCode(context)) return Result.Invalid("Cle destinee a un autre appareil")
            Result.Valid(plan, exp, name)
        } catch (e: Exception) {
            Result.Invalid("Cle illisible")
        }
    }

    /** Active si la cle est valide (et non expiree pour un essai). */
    fun activate(context: Context, license: String): Result {
        val r = verify(context, license)
        if (r is Result.Valid) {
            if (r.plan == "trial" && effectiveToday(context) > r.expDay) {
                return Result.Invalid("Periode d'essai expiree")
            }
            prefs(context).edit().putString(KEY_LICENSE, license.trim()).apply()
        }
        return r
    }

    /** Vrai si une licence valide et non expiree est enregistree. */
    fun isActivated(context: Context): Boolean {
        val lic = prefs(context).getString(KEY_LICENSE, null) ?: return false
        val r = verify(context, lic)
        if (r !is Result.Valid) return false
        if (r.plan == "trial") {
            return effectiveToday(context) <= r.expDay
        }
        return true
    }

    /** Infos licence courante (pour affichage), ou null. */
    fun current(context: Context): Result.Valid? {
        val lic = prefs(context).getString(KEY_LICENSE, null) ?: return null
        return verify(context, lic) as? Result.Valid
    }

    fun daysLeft(context: Context, v: Result.Valid): Long =
        if (v.plan == "trial") (v.expDay - effectiveToday(context)).coerceAtLeast(0) else -1

    /** Jour courant anti-recul : ne diminue jamais, meme si on recule l'horloge. */
    private fun effectiveToday(context: Context): Long {
        val p = prefs(context)
        val today = todayEpochDay()
        val last = p.getLong(KEY_LASTDAY, 0L)
        val eff = maxOf(today, last)
        if (eff != last) p.edit().putLong(KEY_LASTDAY, eff).apply()
        return eff
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

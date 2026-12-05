package com.lexnicholls.purephone

import android.content.Context
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import java.util.Locale

object PhoneNumberNormalizer {

    /**
     * Removes spaces, hyphens, parentheses, dots, and non-digit/non-plus characters.
     */
    fun clean(number: String): String {
        if (number.isBlank()) return ""
        val trimmed = number.trim()
        val hasLeadingPlus = trimmed.startsWith("+")
        val digitsOnly = trimmed.replace(Regex("[^0-9]"), "")
        return if (hasLeadingPlus) "+$digitsOnly" else digitsOnly
    }

    /**
     * Gets the device country ISO code (upper case) or defaults to "CO".
     */
    fun getCountryIso(context: Context): String {
        return try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            val simCountry = tm?.simCountryIso
            val networkCountry = tm?.networkCountryIso
            val countryIso = when {
                !simCountry.isNullOrBlank() -> simCountry
                !networkCountry.isNullOrBlank() -> networkCountry
                else -> Locale.getDefault().country
            }
            if (!countryIso.isNullOrBlank()) countryIso.uppercase(Locale.ROOT) else "CO"
        } catch (_: Exception) {
            "CO"
        }
    }

    /**
     * Normalizes a phone number into E.164 format using the device country code with fallback to "CO".
     */
    fun normalizeToE164(number: String, context: Context, defaultCountryIso: String = "CO"): String {
        val cleaned = clean(number)
        if (cleaned.isBlank()) return ""

        val countryIso = getCountryIso(context).ifBlank { defaultCountryIso }
        val formatted = PhoneNumberUtils.formatNumberToE164(cleaned, countryIso)

        return formatted ?: cleaned
    }

    /**
     * Compares two phone numbers safely without using literal String.contains() or String ==.
     * Uses PhoneNumberUtils.compare(context, number1, number2) as the primary check,
     * with E.164 normalization and cleaned digit fallbacks.
     */
    @Suppress("DEPRECATION")
    fun areEqual(context: Context, number1: String, number2: String): Boolean {
        if (number1.isBlank() || number2.isBlank()) return false

        // Primary check using Android's PhoneNumberUtils.compare
        if (PhoneNumberUtils.compare(context, number1, number2)) {
            return true
        }

        // Secondary check: Compare E.164 normalized values
        val norm1 = normalizeToE164(number1, context)
        val norm2 = normalizeToE164(number2, context)
        if (norm1.isNotBlank() && norm2.isNotBlank() && norm1.equals(norm2, ignoreCase = true)) {
            return true
        }

        // Tertiary check: Compare cleaned digits
        val clean1 = clean(number1)
        val clean2 = clean(number2)
        return clean1.isNotBlank() && clean2.isNotBlank() && clean1.equals(clean2, ignoreCase = true)
    }
}

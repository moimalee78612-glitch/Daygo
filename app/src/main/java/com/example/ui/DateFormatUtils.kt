package com.example.ui

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateFormatUtils {
    private const val ISO_PATTERN = "yyyy-MM-dd"

    fun todayIso(): String =
        SimpleDateFormat(ISO_PATTERN, Locale.US).format(Date())

    fun isoFromMillis(millis: Long): String =
        SimpleDateFormat(ISO_PATTERN, Locale.US).format(Date(millis))

    fun millisFromIso(iso: String): Long {
        return try {
            SimpleDateFormat(ISO_PATTERN, Locale.US).parse(iso)?.time ?: System.currentTimeMillis()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    fun displayFullDate(iso: String = todayIso()): String {
        return try {
            val date = SimpleDateFormat(ISO_PATTERN, Locale.US).parse(iso) ?: return iso
            SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(date)
        } catch (_: Exception) {
            iso
        }
    }

    fun displayShortDate(iso: String): String {
        return try {
            val date = SimpleDateFormat(ISO_PATTERN, Locale.US).parse(iso) ?: return iso
            SimpleDateFormat("dd MMM", Locale.getDefault()).format(date)
        } catch (_: Exception) {
            iso
        }
    }

    fun displayDayName(iso: String): String {
        return try {
            val date = SimpleDateFormat(ISO_PATTERN, Locale.US).parse(iso) ?: return ""
            SimpleDateFormat("EEE", Locale.getDefault()).format(date)
        } catch (_: Exception) {
            ""
        }
    }

    fun displayDayNumber(iso: String): String {
        return try {
            val date = SimpleDateFormat(ISO_PATTERN, Locale.US).parse(iso) ?: return ""
            SimpleDateFormat("d", Locale.getDefault()).format(date)
        } catch (_: Exception) {
            ""
        }
    }

    fun displayTimestamp(millis: Long): String {
        return SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(millis))
    }

    fun surroundingDates(centerIso: String, daysBefore: Int = 3, daysAfter: Int = 10): List<String> {
        val formatter = SimpleDateFormat(ISO_PATTERN, Locale.US)
        val cal = Calendar.getInstance()
        cal.timeInMillis = millisFromIso(centerIso)
        cal.add(Calendar.DAY_OF_YEAR, -daysBefore)
        return List(daysBefore + daysAfter + 1) {
            val value = formatter.format(cal.time)
            cal.add(Calendar.DAY_OF_YEAR, 1)
            value
        }
    }

    fun greetingForHour(hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String {
        return when (hour) {
            in 4..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Good night"
        }
    }

    fun formatCurrency(amount: Double, symbol: String = "₹"): String {
        val locale = if (symbol == "₹") Locale("en", "IN") else Locale.getDefault()
        val nf = NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
            maximumFractionDigits = 2
        }
        return "$symbol${nf.format(amount)}"
    }

    data class CountryCode(
        val code: String,
        val country: String,
        val label: String,
        val expectedDigits: Int? = null
    )

    val supportedCountryCodes = listOf(
        CountryCode(code = "+91", country = "IN", label = "India (+91)", expectedDigits = 10),
        CountryCode(code = "+1", country = "US", label = "US / Canada (+1)", expectedDigits = 10),
        CountryCode(code = "+44", country = "GB", label = "United Kingdom (+44)", expectedDigits = 10),
        CountryCode(code = "+971", country = "AE", label = "UAE (+971)", expectedDigits = 9),
        CountryCode(code = "+61", country = "AU", label = "Australia (+61)", expectedDigits = 9)
    )

    fun splitMobile(raw: String): Pair<String, String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "+91" to ""
        if (trimmed.startsWith("+")) {
            val matched = supportedCountryCodes
                .sortedByDescending { it.code.length }
                .firstOrNull { trimmed.startsWith(it.code) }
            if (matched != null) {
                val local = trimmed.removePrefix(matched.code).filter(Char::isDigit).take(14 - matched.code.length + 1)
                return matched.code to local
            }
        }
        val digits = trimmed.filter(Char::isDigit).take(10)
        return "+91" to digits
    }

    fun combineMobile(countryCode: String, localDigits: String): String {
        val digits = localDigits.filter(Char::isDigit)
        if (digits.isEmpty()) return ""
        val prefix = if (countryCode.startsWith("+")) countryCode else "+$countryCode"
        return "$prefix$digits".take(15)
    }

    fun isValidMobile(countryCode: String, localDigits: String): Boolean {
        val digits = localDigits.filter(Char::isDigit)
        if (digits.isEmpty()) return true
        val entry = supportedCountryCodes.firstOrNull { it.code == countryCode }
        val expected = entry?.expectedDigits
        val combinedLen = countryCode.length + digits.length
        return if (expected != null) {
            digits.length == expected && combinedLen <= 15
        } else {
            digits.length in 7..12 && combinedLen <= 15
        }
    }

    fun formatMobile(mobile: String): String {
        val trimmed = mobile.trim()
        if (trimmed.isEmpty()) return "No phone number added"
        val (code, local) = splitMobile(trimmed)
        if (local.isEmpty()) return "No phone number added"
        return when {
            code == "+91" && local.length == 10 ->
                "+91 ${local.substring(0, 5)} ${local.substring(5)}"
            code == "+1" && local.length == 10 ->
                "+1 (${local.substring(0, 3)}) ${local.substring(3, 6)}-${local.substring(6)}"
            local.length > 5 ->
                "$code ${local.substring(0, 5)} ${local.substring(5)}"
            else -> "$code $local"
        }
    }

    fun initials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "DG"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.getDefault())
            else -> "${parts.first().first()}${parts.last().first()}".uppercase(Locale.getDefault())
        }
    }
}

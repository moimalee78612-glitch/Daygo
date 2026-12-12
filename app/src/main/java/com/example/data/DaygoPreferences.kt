package com.example.data

import android.content.Context
import android.content.SharedPreferences

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

data class UserPrefs(
    val loggedIn: Boolean = false,
    val userName: String = "",
    val mobile: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val currencySymbol: String = "₹",
    val monthlyBudget: Double = 0.0
)

class DaygoPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): UserPrefs {
        val themeStr = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        val budgetRaw = prefs.getString(KEY_MONTHLY_BUDGET, "0.0") ?: "0.0"
        return UserPrefs(
            loggedIn = prefs.getBoolean(KEY_LOGGED_IN, false),
            userName = prefs.getString(KEY_USER_NAME, "") ?: "",
            mobile = prefs.getString(KEY_MOBILE, "") ?: "",
            themeMode = theme,
            currencySymbol = prefs.getString(KEY_CURRENCY, "₹") ?: "₹",
            monthlyBudget = budgetRaw.toDoubleOrNull() ?: 0.0
        )
    }

    fun setSession(loggedIn: Boolean, userName: String, mobile: String) {
        prefs.edit()
            .putBoolean(KEY_LOGGED_IN, loggedIn)
            .putString(KEY_USER_NAME, userName.trim())
            .putString(KEY_MOBILE, mobile.trim())
            .apply()
    }

    fun setLoggedIn(loggedIn: Boolean) {
        prefs.edit().putBoolean(KEY_LOGGED_IN, loggedIn).apply()
    }

    fun setProfile(userName: String, mobile: String) {
        prefs.edit()
            .putString(KEY_USER_NAME, userName.trim())
            .putString(KEY_MOBILE, mobile.trim())
            .apply()
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun setCurrencySymbol(symbol: String) {
        prefs.edit().putString(KEY_CURRENCY, symbol).apply()
    }

    fun setMonthlyBudget(amount: Double) {
        prefs.edit().putString(KEY_MONTHLY_BUDGET, amount.toString()).apply()
    }

    fun getPendingMobile(): String {
        return prefs.getString(KEY_PENDING_MOBILE, "") ?: ""
    }

    fun setPendingMobile(mobile: String) {
        prefs.edit().putString(KEY_PENDING_MOBILE, mobile.trim().take(15)).apply()
    }

    fun clearPendingMobile() {
        prefs.edit().remove(KEY_PENDING_MOBILE).apply()
    }

    companion object {
        private const val PREFS_NAME = "daygo_storage"
        private const val KEY_LOGGED_IN = "loggedIn"
        private const val KEY_USER_NAME = "userName"
        private const val KEY_MOBILE = "mobile"
        private const val KEY_PENDING_MOBILE = "pendingMobile"
        private const val KEY_THEME_MODE = "themeMode"
        private const val KEY_CURRENCY = "currencySymbol"
        private const val KEY_MONTHLY_BUDGET = "monthlyBudget"
    }
}

package com.spendledger.tracker

import android.content.Context

object ExpensePrefs {
    private const val PREFS_NAME = "spendledger_prefs"
    private const val KEY_CURRENCY = "currency_symbol"

    val CURRENCIES = listOf("RM", "$", "€", "£", "S$", "¥")

    fun getCurrency(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CURRENCY, "RM") ?: "RM"

    fun setCurrency(context: Context, symbol: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CURRENCY, symbol)
            .apply()
    }
}

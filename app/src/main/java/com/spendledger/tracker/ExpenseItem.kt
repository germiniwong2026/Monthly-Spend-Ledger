package com.spendledger.tracker

data class ExpenseItem(
    val id: Long,
    val title: String,
    val amount: Double,
    val category: String,
    val isMonthly: Boolean,
    val startYearMonth: Int,
    val endYearMonth: Int?,
    val notes: String,
    val isPaid: Boolean
)

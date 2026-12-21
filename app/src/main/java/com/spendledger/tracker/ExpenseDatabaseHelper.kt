package com.spendledger.tracker

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class ExpenseDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    companion object {
        private const val DB_NAME = "spendledger.db"
        private const val DB_VERSION = 1

        private const val TABLE_EXPENSES = "expenses"
        private const val TABLE_PAID = "monthly_paid"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_EXPENSES (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                amount REAL NOT NULL,
                category TEXT NOT NULL,
                is_monthly INTEGER NOT NULL,
                start_ym INTEGER NOT NULL,
                end_ym INTEGER,
                notes TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_PAID (
                expense_id INTEGER NOT NULL,
                year_month INTEGER NOT NULL,
                is_paid INTEGER NOT NULL,
                PRIMARY KEY (expense_id, year_month)
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_PAID")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_EXPENSES")
        onCreate(db)
    }

    fun getExpensesForMonth(targetYm: Int): List<ExpenseItem> {
        val result = mutableListOf<ExpenseItem>()
        val ymStr = targetYm.toString()
        val cursor = readableDatabase.rawQuery(
            """
            SELECT e.id, e.title, e.amount, e.category, e.is_monthly, e.start_ym, e.end_ym, e.notes,
                   COALESCE(p.is_paid, 0) AS is_paid
            FROM $TABLE_EXPENSES e
            LEFT JOIN $TABLE_PAID p ON p.expense_id = e.id AND p.year_month = ?
            WHERE (e.is_monthly = 0 AND e.start_ym = ?)
               OR (e.is_monthly = 1 AND e.start_ym <= ? AND (e.end_ym IS NULL OR e.end_ym >= ?))
            ORDER BY e.is_monthly DESC, e.created_at DESC
            """.trimIndent(),
            arrayOf(ymStr, ymStr, ymStr, ymStr)
        )

        cursor.use { c ->
            while (c.moveToNext()) {
                val endYm = if (c.isNull(6)) null else c.getInt(6)
                result.add(
                    ExpenseItem(
                        id = c.getLong(0),
                        title = c.getString(1),
                        amount = c.getDouble(2),
                        category = c.getString(3),
                        isMonthly = c.getInt(4) == 1,
                        startYearMonth = c.getInt(5),
                        endYearMonth = endYm,
                        notes = c.getString(7) ?: "",
                        isPaid = c.getInt(8) == 1
                    )
                )
            }
        }
        return result
    }

    fun insertExpense(
        title: String,
        amount: Double,
        category: String,
        isMonthly: Boolean,
        startYm: Int,
        notes: String
    ): Long {
        val values = ContentValues().apply {
            put("title", title)
            put("amount", amount)
            put("category", category)
            put("is_monthly", if (isMonthly) 1 else 0)
            put("start_ym", startYm)
            putNull("end_ym")
            put("notes", notes)
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insert(TABLE_EXPENSES, null, values)
    }

    fun updateExpenseAllMonths(
        id: Long,
        title: String,
        amount: Double,
        category: String,
        isMonthly: Boolean,
        notes: String
    ) {
        val values = ContentValues().apply {
            put("title", title)
            put("amount", amount)
            put("category", category)
            put("is_monthly", if (isMonthly) 1 else 0)
            put("notes", notes)
            if (!isMonthly) {
                putNull("end_ym")
            }
        }
        writableDatabase.update(TABLE_EXPENSES, values, "id = ?", arrayOf(id.toString()))
    }

    fun stopMonthlyFromMonth(id: Long, stopFromYm: Int) {
        val values = ContentValues().apply {
            put("end_ym", stopFromYm - 1)
        }
        writableDatabase.update(TABLE_EXPENSES, values, "id = ?", arrayOf(id.toString()))
    }

    fun deleteExpenseAllMonths(id: Long) {
        val db = writableDatabase
        db.delete(TABLE_PAID, "expense_id = ?", arrayOf(id.toString()))
        db.delete(TABLE_EXPENSES, "id = ?", arrayOf(id.toString()))
    }

    fun setPaidForMonth(expenseId: Long, yearMonth: Int, isPaid: Boolean) {
        val values = ContentValues().apply {
            put("expense_id", expenseId)
            put("year_month", yearMonth)
            put("is_paid", if (isPaid) 1 else 0)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_PAID,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }
}

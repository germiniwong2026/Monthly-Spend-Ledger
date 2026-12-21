package com.spendledger.tracker

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.spendledger.tracker.databinding.ActivityMainBinding
import com.spendledger.tracker.databinding.DialogAddExpenseBinding
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private enum class FilterMode { ALL, MONTHLY, ONE_TIME }

    private lateinit var binding: ActivityMainBinding
    private lateinit var db: ExpenseDatabaseHelper
    private lateinit var adapter: ExpensesAdapter

    private var selectedYearMonth: Int = currentYearMonth()
    private var filterMode: FilterMode = FilterMode.ALL

    private val categories = listOf(
        "Housing",
        "Utilities",
        "Subscriptions",
        "Transport",
        "Food",
        "Insurance",
        "Other"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        db = ExpenseDatabaseHelper(this)
        setupRecyclerView()
        setupControls()
        refreshMonthView()
    }

    override fun onDestroy() {
        db.close()
        super.onDestroy()
    }

    private fun setupRecyclerView() {
        adapter = ExpensesAdapter(
            onPaidToggled = { item, isPaid ->
                db.setPaidForMonth(item.id, selectedYearMonth, isPaid)
                refreshMonthView()
            },
            onEdit = { item -> showExpenseDialog(existing = item) },
            onDelete = { item -> confirmDeleteExpense(item) }
        )
        binding.rvExpenses.layoutManager = LinearLayoutManager(this)
        binding.rvExpenses.adapter = adapter
    }

    private fun setupControls() {
        binding.btnPrevMonth.setOnClickListener {
            selectedYearMonth -= 1
            refreshMonthView()
        }

        binding.btnNextMonth.setOnClickListener {
            selectedYearMonth += 1
            refreshMonthView()
        }

        binding.btnCurrency.setOnClickListener {
            showCurrencyPicker()
        }

        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            filterMode = when (checkedIds.firstOrNull()) {
                R.id.chipMonthly -> FilterMode.MONTHLY
                R.id.chipOneTime -> FilterMode.ONE_TIME
                else -> FilterMode.ALL
            }
            refreshMonthView()
        }

        binding.fabAddExpense.setOnClickListener {
            showExpenseDialog(existing = null)
        }
    }

    private fun refreshMonthView() {
        val currency = ExpensePrefs.getCurrency(this)
        binding.btnCurrency.text = currency
        binding.tvCurrentMonth.text = formatYearMonth(selectedYearMonth)

        val allForMonth = db.getExpensesForMonth(selectedYearMonth)
        val total = allForMonth.sumOf { it.amount }
        val monthlyTotal = allForMonth.filter { it.isMonthly }.sumOf { it.amount }
        val oneTimeTotal = allForMonth.filter { !it.isMonthly }.sumOf { it.amount }
        val paidCount = allForMonth.count { it.isPaid }

        binding.tvMonthTotal.text = "Total: $currency ${formatMoney(total)}"
        binding.tvMonthlySubtotal.text = "Monthly: $currency ${formatMoney(monthlyTotal)}"
        binding.tvOneTimeSubtotal.text = "One-Time: $currency ${formatMoney(oneTimeTotal)}"
        binding.tvPaidSummary.text = "$paidCount of ${allForMonth.size} settled this month"

        val visibleItems = when (filterMode) {
            FilterMode.ALL -> allForMonth
            FilterMode.MONTHLY -> allForMonth.filter { it.isMonthly }
            FilterMode.ONE_TIME -> allForMonth.filter { !it.isMonthly }
        }

        binding.tvEmptyState.visibility = if (visibleItems.isEmpty()) View.VISIBLE else View.GONE
        adapter.submitList(visibleItems, currency)
    }

    private fun showExpenseDialog(existing: ExpenseItem?) {
        val dialogBinding = DialogAddExpenseBinding.inflate(LayoutInflater.from(this))
        val catAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, categories).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        dialogBinding.spinnerCategory.adapter = catAdapter

        if (existing != null) {
            dialogBinding.etTitle.setText(existing.title)
            dialogBinding.etAmount.setText(String.format(Locale.US, "%.2f", existing.amount))
            val catIndex = categories.indexOf(existing.category).coerceAtLeast(0)
            dialogBinding.spinnerCategory.setSelection(catIndex)
            if (existing.isMonthly) {
                dialogBinding.rbMonthly.isChecked = true
            } else {
                dialogBinding.rbOneTime.isChecked = true
            }
            dialogBinding.etNotes.setText(existing.notes)
        } else {
            dialogBinding.rbMonthly.isChecked = true
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (existing == null) "Add Expense" else "Edit Expense")
            .setView(dialogBinding.root)
            .setNegativeButton("Cancel", null)
            .setPositiveButton(if (existing == null) "Save" else "Update", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val title = dialogBinding.etTitle.text?.toString()?.trim().orEmpty()
                val amountText = dialogBinding.etAmount.text?.toString()?.trim().orEmpty()
                val amount = amountText.toDoubleOrNull()

                if (title.isEmpty()) {
                    Toast.makeText(this, "Enter an expense name", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (amount == null || amount <= 0.0) {
                    Toast.makeText(this, "Enter a valid amount", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                val category = categories[dialogBinding.spinnerCategory.selectedItemPosition]
                val isMonthly = dialogBinding.rbMonthly.isChecked
                val notes = dialogBinding.etNotes.text?.toString()?.trim().orEmpty()

                if (existing == null) {
                    db.insertExpense(
                        title = title,
                        amount = amount,
                        category = category,
                        isMonthly = isMonthly,
                        startYm = selectedYearMonth,
                        notes = notes
                    )
                    dialog.dismiss()
                    refreshMonthView()
                } else if (existing.isMonthly && existing.startYearMonth < selectedYearMonth) {
                    dialog.dismiss()
                    promptCarriedForwardUpdate(existing, title, amount, category, isMonthly, notes)
                } else {
                    db.updateExpenseAllMonths(
                        id = existing.id,
                        title = title,
                        amount = amount,
                        category = category,
                        isMonthly = isMonthly,
                        notes = notes
                    )
                    dialog.dismiss()
                    refreshMonthView()
                }
            }
        }

        dialog.show()
    }

    private fun promptCarriedForwardUpdate(
        existing: ExpenseItem,
        title: String,
        amount: Double,
        category: String,
        isMonthly: Boolean,
        notes: String
    ) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Apply Changes")
            .setMessage("This is a carried-forward monthly expense. How should your edit apply?")
            .setPositiveButton("This Month & Future") { _, _ ->
                db.stopMonthlyFromMonth(existing.id, selectedYearMonth)
                db.insertExpense(
                    title = title,
                    amount = amount,
                    category = category,
                    isMonthly = isMonthly,
                    startYm = selectedYearMonth,
                    notes = notes
                )
                refreshMonthView()
            }
            .setNeutralButton("All Months (History Too)") { _, _ ->
                db.updateExpenseAllMonths(existing.id, title, amount, category, isMonthly, notes)
                refreshMonthView()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDeleteExpense(item: ExpenseItem) {
        if (item.isMonthly && item.startYearMonth < selectedYearMonth) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Stop or Delete Monthly Expense")
                .setMessage("\"${item.title}\" was carried forward from an earlier month.")
                .setPositiveButton("Stop From This Month Onward") { _, _ ->
                    db.stopMonthlyFromMonth(item.id, selectedYearMonth)
                    refreshMonthView()
                }
                .setNeutralButton("Delete All Months") { _, _ ->
                    db.deleteExpenseAllMonths(item.id)
                    refreshMonthView()
                }
                .setNegativeButton("Cancel", null)
                .show()
        } else {
            MaterialAlertDialogBuilder(this)
                .setTitle("Delete Expense")
                .setMessage("Remove \"${item.title}\"?")
                .setPositiveButton("Delete") { _, _ ->
                    db.deleteExpenseAllMonths(item.id)
                    refreshMonthView()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun showCurrencyPicker() {
        val options = ExpensePrefs.CURRENCIES.toTypedArray()
        val currentIdx = options.indexOf(ExpensePrefs.getCurrency(this)).coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle("Select Currency")
            .setSingleChoiceItems(options, currentIdx) { dialog, which ->
                ExpensePrefs.setCurrency(this, options[which])
                dialog.dismiss()
                refreshMonthView()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun currentYearMonth(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
    }

    private fun formatYearMonth(ym: Int): String {
        val year = ym / 12
        val month = ym % 12
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
    }

    private fun formatMoney(value: Double): String {
        return NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }.format(value)
    }
}

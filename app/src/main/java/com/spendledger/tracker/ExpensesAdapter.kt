package com.spendledger.tracker

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.spendledger.tracker.databinding.ItemExpenseBinding
import java.text.NumberFormat
import java.util.Locale

class ExpensesAdapter(
    private val onPaidToggled: (ExpenseItem, Boolean) -> Unit,
    private val onEdit: (ExpenseItem) -> Unit,
    private val onDelete: (ExpenseItem) -> Unit
) : RecyclerView.Adapter<ExpensesAdapter.ViewHolder>() {

    private val items = mutableListOf<ExpenseItem>()
    private var currencySymbol: String = "RM"

    fun submitList(newItems: List<ExpenseItem>, currency: String) {
        items.clear()
        items.addAll(newItems)
        currencySymbol = currency
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemExpenseBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(private val binding: ItemExpenseBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: ExpenseItem) {
            val ctx = binding.root.context
            binding.cbPaid.setOnCheckedChangeListener(null)
            binding.cbPaid.isChecked = item.isPaid

            binding.tvExpenseTitle.text = item.title
            if (item.isPaid) {
                binding.tvExpenseTitle.paintFlags =
                    binding.tvExpenseTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                binding.tvExpenseTitle.alpha = 0.6f
            } else {
                binding.tvExpenseTitle.paintFlags =
                    binding.tvExpenseTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                binding.tvExpenseTitle.alpha = 1.0f
            }

            val scheduleLabel = if (item.isMonthly) {
                "Monthly · Auto carry forward"
            } else {
                "One-Time · This month only"
            }
            binding.tvExpenseMeta.text = "${item.category} · $scheduleLabel"
            binding.tvExpenseMeta.setTextColor(
                ContextCompat.getColor(
                    ctx,
                    if (item.isMonthly) R.color.monthly_tint else R.color.onetime_tint
                )
            )

            val nf = NumberFormat.getNumberInstance(Locale.US).apply {
                minimumFractionDigits = 2
                maximumFractionDigits = 2
            }
            binding.tvExpenseAmount.text = "$currencySymbol ${nf.format(item.amount)}"

            if (item.notes.isNotBlank()) {
                binding.tvExpenseNotes.visibility = View.VISIBLE
                binding.tvExpenseNotes.text = item.notes
            } else {
                binding.tvExpenseNotes.visibility = View.GONE
            }

            binding.cbPaid.setOnCheckedChangeListener { _, isChecked ->
                onPaidToggled(item, isChecked)
            }
            binding.btnEditExpense.setOnClickListener { onEdit(item) }
            binding.btnDeleteExpense.setOnClickListener { onDelete(item) }
        }
    }
}

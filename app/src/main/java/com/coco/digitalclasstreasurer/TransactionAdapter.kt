package com.coco.digitalclasstreasurer

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView

class TransactionAdapter(
    private var transactions: List<Transaction>,
    private val onDelete: ((Transaction) -> Unit)? = null
) : RecyclerView.Adapter<TransactionAdapter.TransactionViewHolder>() {

    class TransactionViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvTitle: TextView = view.findViewById(R.id.tvTitle)
        val tvDate: TextView = view.findViewById(R.id.tvDate)
        val tvAmount: TextView = view.findViewById(R.id.tvAmount)
        val iconBg: View = view.findViewById(R.id.iconBg)
        val ivIcon: android.widget.ImageView = view.findViewById(R.id.ivIcon)
    }

    fun updateData(newTransactions: List<Transaction>) {
        transactions = newTransactions
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TransactionViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_transaction, parent, false)
        return TransactionViewHolder(view)
    }

    override fun onBindViewHolder(holder: TransactionViewHolder, position: Int) {
        val transaction = transactions[position]
        holder.tvTitle.text = transaction.title
        holder.tvDate.text = transaction.date
        holder.tvAmount.text = if (transaction.isIncome) "+Rp ${transaction.amount}" else "-Rp ${transaction.amount}"
        
        if (transaction.isIncome) {
            holder.tvAmount.setTextColor(ContextCompat.getColor(holder.itemView.context, R.color.status_green))
            holder.ivIcon.setImageResource(R.drawable.ic_arrow_up)
            holder.ivIcon.setColorFilter(ContextCompat.getColor(holder.itemView.context, R.color.status_green))
            holder.iconBg.setBackgroundResource(R.drawable.bg_circle_green_light)
        } else {
            holder.tvAmount.setTextColor(ContextCompat.getColor(holder.itemView.context, R.color.status_red))
            holder.ivIcon.setImageResource(R.drawable.ic_arrow_down)
            holder.ivIcon.setColorFilter(ContextCompat.getColor(holder.itemView.context, R.color.status_red))
            holder.iconBg.setBackgroundResource(R.drawable.bg_circle_red_light)
        }

        holder.itemView.setOnLongClickListener {
            onDelete?.invoke(transaction)
            true
        }
    }

    override fun getItemCount(): Int = transactions.size
}
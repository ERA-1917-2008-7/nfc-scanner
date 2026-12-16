package com.nfcscanner.app

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.nfcscanner.app.databinding.ItemHistoryBinding
import com.nfcscanner.app.nfc.TagData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistoryAdapter(
    private var items: List<TagData>,
    private val onClick: (TagData) -> Unit
) : RecyclerView.Adapter<HistoryAdapter.ViewHolder>() {

    private val dateFormat = SimpleDateFormat("d MMM, HH:mm", Locale("ru"))

    inner class ViewHolder(val binding: ItemHistoryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.binding.itemUid.text = "UID: ${item.uid}"
        val techShort = item.techList.joinToString(", ")
        holder.binding.itemSummary.text = "$techShort • ${dateFormat.format(Date(item.timestamp))}"
        holder.binding.root.setOnClickListener { onClick(item) }
    }

    override fun getItemCount() = items.size

    fun updateData(newItems: List<TagData>) {
        items = newItems
        notifyDataSetChanged()
    }
}

package com.nfcscanner.app

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.nfcscanner.app.databinding.ItemApduLogBinding

class ApduLogAdapter(private val items: List<Pair<String, String>>) :
    RecyclerView.Adapter<ApduLogAdapter.ViewHolder>() {

    inner class ViewHolder(val binding: ItemApduLogBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemApduLogBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val (cmd, resp) = items[position]
        holder.binding.cmdText.text = "→ $cmd"
        holder.binding.respText.text = "← $resp"
    }

    override fun getItemCount() = items.size
}

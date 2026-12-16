package com.nfcscanner.app

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.nfcscanner.app.databinding.ItemEmulateProfileBinding
import com.nfcscanner.app.nfc.EmulationProfile

class ProfileAdapter(
    private val items: List<EmulationProfile>,
    private val activeId: String?,
    private val onActivate: (EmulationProfile) -> Unit,
    private val onDelete: (EmulationProfile) -> Unit
) : RecyclerView.Adapter<ProfileAdapter.ViewHolder>() {

    inner class ViewHolder(val binding: ItemEmulateProfileBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemEmulateProfileBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.binding.profileName.text = item.name
        holder.binding.profileMode.text = if (item.mode == EmulationProfile.Mode.NDEF) {
            "NDEF-метка"
        } else {
            "Replay (${item.capturedApdus.size} команд)"
        }
        val isActive = item.id == activeId
        holder.binding.activateSwitch.text = holder.binding.root.context.getString(
            if (isActive) R.string.deactivate else R.string.activate
        )
        holder.binding.activateSwitch.setOnClickListener { onActivate(item) }
        holder.binding.deleteProfileButton.setOnClickListener { onDelete(item) }
    }

    override fun getItemCount() = items.size
}

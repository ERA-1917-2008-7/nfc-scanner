package com.nfcscanner.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.nfcscanner.app.databinding.ActivityDetailBinding
import com.nfcscanner.app.databinding.ItemKvBinding
import com.nfcscanner.app.nfc.EmulationProfile
import com.nfcscanner.app.nfc.TagData
import com.nfcscanner.app.storage.EmulationProfileStore

class TagDetailActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_TAG_DATA = "extra_tag_data"
    }

    private lateinit var binding: ActivityDetailBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val data: TagData = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getSerializableExtra(EXTRA_TAG_DATA, TagData::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getSerializableExtra(EXTRA_TAG_DATA) as? TagData
        }) ?: run { finish(); return }

        addRow(getString(R.string.field_uid), data.uid)
        addRow(getString(R.string.field_tech), data.techList.joinToString(", "))
        data.atqa?.let { addRow("ATQA", it) }
        data.sak?.let { addRow("SAK", it) }
        data.historicalBytes?.let { addRow(getString(R.string.field_historical_bytes), it) }
        data.hiLayerResponse?.let { addRow(getString(R.string.field_hilayer), it) }
        data.mifareType?.let { addRow(getString(R.string.field_mifare_type), it) }

        if (data.ndefRecords.isNotEmpty()) {
            addRow(getString(R.string.field_ndef_type), data.ndefType ?: "-")
            addRow(
                getString(R.string.field_ndef_writable),
                if (data.ndefWritable == true) getString(R.string.yes) else getString(R.string.no)
            )
            data.ndefRecords.forEachIndexed { index, rec ->
                val label = "NDEF #${index + 1} (${rec.tnf}:${rec.type})"
                addRow(label, rec.payloadText ?: rec.payloadHex)
            }
        }

        data.memoryDumpHex?.let { addRow(getString(R.string.field_memory_dump), it) }
        data.note?.let { addRow(getString(R.string.field_notes), it) }

        binding.createProfileButton.setOnClickListener { createProfileFromTag(data) }

        if (data.techList.contains("IsoDep")) {
            binding.apduConsoleButton.visibility = View.VISIBLE
            binding.apduConsoleButton.setOnClickListener {
                val intent = Intent(this, ApduConsoleActivity::class.java)
                intent.putExtra(ApduConsoleActivity.EXTRA_SUGGESTED_NAME, "Карта ${data.uid}")
                startActivity(intent)
            }
        }
    }

    private fun addRow(key: String, value: String) {
        val rowBinding = ItemKvBinding.inflate(LayoutInflater.from(this), binding.detailContainer, true)
        rowBinding.kvKey.text = key
        rowBinding.kvValue.text = value
    }

    private fun createProfileFromTag(data: TagData) {
        val store = EmulationProfileStore(this)
        val profile = if (data.ndefRecords.isNotEmpty()) {
            val first = data.ndefRecords.first()
            val isUri = first.tnf == "WELL_KNOWN" && first.type == "U"
            EmulationProfile(
                name = "Метка ${data.uid}",
                mode = EmulationProfile.Mode.NDEF,
                ndefText = first.payloadText ?: "",
                ndefIsUri = isUri
            )
        } else {
            EmulationProfile(
                name = "Карта ${data.uid}",
                mode = EmulationProfile.Mode.APDU_REPLAY
            )
        }
        store.add(profile)
        startActivity(Intent(this, EmulateActivity::class.java))
    }
}

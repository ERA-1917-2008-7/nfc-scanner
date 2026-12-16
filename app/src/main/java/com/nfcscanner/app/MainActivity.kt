package com.nfcscanner.app

import android.app.PendingIntent
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.nfcscanner.app.databinding.ActivityMainBinding
import com.nfcscanner.app.nfc.NfcParser
import com.nfcscanner.app.nfc.TagData
import com.nfcscanner.app.storage.HistoryStore

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var nfcAdapter: NfcAdapter? = null
    private lateinit var historyStore: HistoryStore
    private lateinit var adapter: HistoryAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        historyStore = HistoryStore(this)
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)

        adapter = HistoryAdapter(historyStore.getAll()) { tagData -> openDetail(tagData) }
        binding.historyRecycler.layoutManager = LinearLayoutManager(this)
        binding.historyRecycler.adapter = adapter
        updateEmptyState()

        binding.emulateButton.setOnClickListener {
            startActivity(Intent(this, EmulateActivity::class.java))
        }

        updateStatus()
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
        refreshHistory()
        enableForegroundDispatch()
    }

    override fun onPause() {
        super.onPause()
        nfcAdapter?.disableForegroundDispatch(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun updateStatus() {
        val adapter = nfcAdapter
        binding.statusSubtitle.text = when {
            adapter == null -> getString(R.string.nfc_not_supported)
            !adapter.isEnabled -> getString(R.string.nfc_disabled)
            else -> getString(R.string.nfc_enabled)
        }
    }

    private fun enableForegroundDispatch() {
        val adapter = nfcAdapter ?: return
        if (!adapter.isEnabled) return

        val intent = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, flags)

        val filters = arrayOf(
            IntentFilter(NfcAdapter.ACTION_NDEF_DISCOVERED),
            IntentFilter(NfcAdapter.ACTION_TECH_DISCOVERED),
            IntentFilter(NfcAdapter.ACTION_TAG_DISCOVERED)
        )

        adapter.enableForegroundDispatch(this, pendingIntent, filters, null)
    }

    private fun handleIntent(intent: Intent) {
        val action = intent.action ?: return
        if (action != NfcAdapter.ACTION_TAG_DISCOVERED &&
            action != NfcAdapter.ACTION_TECH_DISCOVERED &&
            action != NfcAdapter.ACTION_NDEF_DISCOVERED
        ) {
            return
        }

        val tag: Tag = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
        }) ?: return

        val data = NfcParser.parse(tag)
        historyStore.add(data)
        refreshHistory()
        binding.scanStatusText.text = getString(R.string.tag_read, data.uid)
        openDetail(data)
    }

    private fun refreshHistory() {
        adapter.updateData(historyStore.getAll())
        updateEmptyState()
    }

    private fun updateEmptyState() {
        val empty = historyStore.getAll().isEmpty()
        binding.emptyHistoryText.visibility = if (empty) View.VISIBLE else View.GONE
        binding.historyRecycler.visibility = if (empty) View.GONE else View.VISIBLE
    }

    private fun openDetail(tagData: TagData) {
        val intent = Intent(this, TagDetailActivity::class.java)
        intent.putExtra(TagDetailActivity.EXTRA_TAG_DATA, tagData)
        startActivity(intent)
    }
}

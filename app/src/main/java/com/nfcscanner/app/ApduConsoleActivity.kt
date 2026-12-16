package com.nfcscanner.app

import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.nfcscanner.app.databinding.ActivityApduConsoleBinding
import com.nfcscanner.app.nfc.EmulationProfile
import com.nfcscanner.app.nfc.NfcParser
import com.nfcscanner.app.storage.EmulationProfileStore
import java.util.concurrent.Executors

/**
 * Ручная консоль для отправки APDU-команд на поднесённую ISO-DEP карту и
 * захвата пар команда→ответ в профиль эмуляции (режим APDU_REPLAY).
 *
 * Это не автоматический "клонировщик": повтор захваченных ответов
 * работает только для карт, которые отвечают статично (без динамической
 * криптографии/счётчиков). Для MIFARE Classic и большинства защищённых
 * карт доступа такой повтор не заменит настоящую аутентификацию.
 */
class ApduConsoleActivity : AppCompatActivity(), NfcAdapter.ReaderCallback {

    companion object {
        const val EXTRA_SUGGESTED_NAME = "extra_suggested_name"
    }

    private lateinit var binding: ActivityApduConsoleBinding
    private val log = mutableListOf<Pair<String, String>>()
    private lateinit var logAdapter: ApduLogAdapter
    private var isoDep: IsoDep? = null
    private var capturedAid: String? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityApduConsoleBinding.inflate(layoutInflater)
        setContentView(binding.root)

        logAdapter = ApduLogAdapter(log)
        binding.apduLogRecycler.layoutManager = LinearLayoutManager(this)
        binding.apduLogRecycler.adapter = logAdapter

        binding.sendApduButton.setOnClickListener {
            val text = binding.apduCommandInput.text?.toString()?.trim().orEmpty()
            if (text.isNotEmpty()) sendApdu(text)
        }

        binding.saveProfileButton.setOnClickListener {
            saveCapturedProfile()
        }
    }

    override fun onResume() {
        super.onResume()
        NfcAdapter.getDefaultAdapter(this)?.enableReaderMode(
            this,
            this,
            NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V or
                NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
            null
        )
    }

    override fun onPause() {
        super.onPause()
        NfcAdapter.getDefaultAdapter(this)?.disableReaderMode(this)
        isoDep?.let { try { it.close() } catch (e: Exception) { } }
        isoDep = null
    }

    override fun onTagDiscovered(tag: Tag) {
        val dep = IsoDep.get(tag) ?: run {
            mainHandler.post {
                Toast.makeText(this, R.string.no_card_connected, Toast.LENGTH_SHORT).show()
            }
            return
        }
        try {
            dep.connect()
            dep.timeout = 3000
            isoDep = dep
            mainHandler.post {
                Toast.makeText(this, R.string.card_connected, Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            mainHandler.post {
                Toast.makeText(this, getString(R.string.connection_error, e.message), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun sendApdu(hex: String) {
        val dep = isoDep
        if (dep == null || !dep.isConnected) {
            Toast.makeText(this, R.string.no_card_connected, Toast.LENGTH_SHORT).show()
            return
        }
        val commandBytes = try {
            NfcParser.hexToBytes(hex)
        } catch (e: Exception) {
            Toast.makeText(this, R.string.invalid_hex, Toast.LENGTH_SHORT).show()
            return
        }
        executor.execute {
            try {
                val response = dep.transceive(commandBytes)
                val cmdHex = NfcParser.toHexCompact(commandBytes)
                val respHex = NfcParser.toHexCompact(response)
                if (cmdHex.startsWith("00A40400") && cmdHex.length > 10) {
                    capturedAid = cmdHex.substring(10)
                }
                mainHandler.post {
                    log.add(0, cmdHex to respHex)
                    logAdapter.notifyItemInserted(0)
                    binding.apduCommandInput.setText("")
                }
            } catch (e: Exception) {
                mainHandler.post {
                    Toast.makeText(this, getString(R.string.transceive_error, e.message), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun saveCapturedProfile() {
        if (log.isEmpty()) {
            Toast.makeText(this, R.string.no_card_connected, Toast.LENGTH_SHORT).show()
            return
        }
        val name = intent.getStringExtra(EXTRA_SUGGESTED_NAME) ?: "Replay-профиль"
        val profile = EmulationProfile(
            name = name,
            mode = EmulationProfile.Mode.APDU_REPLAY,
            sourceAid = capturedAid,
            capturedApdus = log.toMutableList()
        )
        EmulationProfileStore(this).add(profile)
        finish()
    }
}

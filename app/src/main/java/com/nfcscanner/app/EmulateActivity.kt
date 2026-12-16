package com.nfcscanner.app

import android.content.ComponentName
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.cardemulation.CardEmulation
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.nfcscanner.app.databinding.ActivityEmulateBinding
import com.nfcscanner.app.nfc.CardEmulationService
import com.nfcscanner.app.nfc.EmulationProfile
import com.nfcscanner.app.storage.EmulationProfileStore

class EmulateActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEmulateBinding
    private lateinit var store: EmulationProfileStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEmulateBinding.inflate(layoutInflater)
        setContentView(binding.root)

        store = EmulationProfileStore(this)
        binding.profileRecycler.layoutManager = LinearLayoutManager(this)

        binding.newProfileButton.setOnClickListener {
            startActivity(Intent(this, EmulateEditActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    private fun refreshList() {
        binding.profileRecycler.adapter = ProfileAdapter(
            store.getAll(),
            store.getActiveProfileId(),
            onActivate = { profile -> activateProfile(profile) },
            onDelete = { profile ->
                store.delete(profile.id)
                refreshList()
            }
        )
    }

    private fun activateProfile(profile: EmulationProfile) {
        val alreadyActive = store.getActiveProfileId() == profile.id
        if (alreadyActive) {
            store.setActiveProfileId(null)
        } else {
            store.setActiveProfileId(profile.id)
            registerDynamicAid(profile)
        }
        refreshList()
    }

    private fun registerDynamicAid(profile: EmulationProfile) {
        val aid = profile.sourceAid?.replace(" ", "")?.takeIf { it.isNotBlank() } ?: return
        val nfcAdapter = NfcAdapter.getDefaultAdapter(this) ?: return
        try {
            val cardEmulation = CardEmulation.getInstance(nfcAdapter)
            val component = ComponentName(this, CardEmulationService::class.java)
            cardEmulation.registerAidsForService(component, CardEmulation.CATEGORY_OTHER, listOf(aid))
        } catch (e: Exception) {
            // Некоторые устройства/прошивки не поддерживают динамическую регистрацию AID.
        }
    }
}

package com.nfcscanner.app

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.nfcscanner.app.databinding.ActivityEmulateEditBinding
import com.nfcscanner.app.nfc.EmulationProfile
import com.nfcscanner.app.storage.EmulationProfileStore

class EmulateEditActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEmulateEditBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEmulateEditBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.typeToggleGroup.check(binding.typeTextButton.id)

        binding.saveProfileButton.setOnClickListener {
            val name = binding.nameInput.text?.toString()?.trim().orEmpty()
            val content = binding.contentInput.text?.toString()?.trim().orEmpty()

            binding.nameLayout.error = if (name.isEmpty()) getString(R.string.required_field) else null
            binding.contentLayout.error = if (content.isEmpty()) getString(R.string.required_field) else null
            if (name.isEmpty() || content.isEmpty()) return@setOnClickListener

            val isUri = binding.typeToggleGroup.checkedButtonId == binding.typeUriButton.id
            val profile = EmulationProfile(
                name = name,
                mode = EmulationProfile.Mode.NDEF,
                ndefText = content,
                ndefIsUri = isUri
            )
            EmulationProfileStore(this).add(profile)
            finish()
        }
    }
}

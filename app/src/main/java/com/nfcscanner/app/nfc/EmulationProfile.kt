package com.nfcscanner.app.nfc

import java.io.Serializable
import java.util.UUID

data class EmulationProfile(
    val id: String = UUID.randomUUID().toString(),
    var name: String,
    val mode: Mode,
    var ndefText: String? = null,
    var ndefIsUri: Boolean = false,
    var sourceAid: String? = null,
    var capturedApdus: MutableList<Pair<String, String>> = mutableListOf()
) : Serializable {
    enum class Mode { NDEF, APDU_REPLAY }
}

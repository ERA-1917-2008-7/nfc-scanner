package com.nfcscanner.app.nfc

import java.io.Serializable

data class NdefRecordInfo(
    val tnf: String,
    val type: String,
    val payloadHex: String,
    val payloadText: String?
) : Serializable

data class TagData(
    val timestamp: Long,
    val uid: String,
    val techList: List<String>,
    val atqa: String? = null,
    val sak: String? = null,
    val historicalBytes: String? = null,
    val hiLayerResponse: String? = null,
    val ndefType: String? = null,
    val ndefWritable: Boolean? = null,
    val ndefMaxSize: Int? = null,
    val ndefRecords: List<NdefRecordInfo> = emptyList(),
    val mifareType: String? = null,
    val memoryDumpHex: String? = null,
    val note: String? = null
) : Serializable

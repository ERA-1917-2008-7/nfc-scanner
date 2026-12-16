package com.nfcscanner.app.nfc

import android.nfc.NdefRecord
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.nfc.tech.MifareClassic
import android.nfc.tech.MifareUltralight
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.nfc.tech.NfcA
import android.nfc.tech.NfcB
import android.nfc.tech.NfcF
import android.nfc.tech.NfcV
import java.nio.charset.Charset

/**
 * Разбирает android.nfc.Tag во всех доступных технологиях и собирает
 * максимально полную информацию: UID, ATQA/SAK, NDEF-записи,
 * дамп памяти (Mifare Classic/Ultralight), ISO-DEP historical bytes и т.д.
 */
object NfcParser {

    // Стандартные (публично известные) ключи Mifare Classic — срабатывают
    // только на заводских/незащищённых картах. Карты с собственными ключами
    // (в т.ч. большинство пропусков и транспортных карт) так не читаются.
    private val DEFAULT_KEYS = listOf(
        byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()),
        byteArrayOf(0xA0.toByte(), 0xA1.toByte(), 0xA2.toByte(), 0xA3.toByte(), 0xA4.toByte(), 0xA5.toByte()),
        byteArrayOf(0xD3.toByte(), 0xF7.toByte(), 0xD3.toByte(), 0xF7.toByte(), 0xD3.toByte(), 0xF7.toByte()),
        byteArrayOf(0, 0, 0, 0, 0, 0),
        byteArrayOf(0xB0.toByte(), 0xB1.toByte(), 0xB2.toByte(), 0xB3.toByte(), 0xB4.toByte(), 0xB5.toByte()),
        byteArrayOf(0x4D.toByte(), 0x3A.toByte(), 0x99.toByte(), 0xC3.toByte(), 0x51.toByte(), 0xDD.toByte())
    )

    fun parse(tag: Tag): TagData {
        val techList = tag.techList.toList()
        val uid = toHex(tag.id)

        var atqa: String? = null
        var sak: String? = null
        var historicalBytes: String? = null
        var hiLayerResponse: String? = null
        var ndefType: String? = null
        var ndefWritable: Boolean? = null
        var ndefMaxSize: Int? = null
        var ndefRecords: List<NdefRecordInfo> = emptyList()
        var mifareType: String? = null
        var memoryDumpHex: String? = null
        val notes = mutableListOf<String>()

        if (techList.contains(NfcA::class.java.name)) {
            try {
                val nfcA = NfcA.get(tag)
                atqa = toHex(nfcA.atqa)
                sak = String.format("%02X", nfcA.sak)
            } catch (e: Exception) {
                notes.add("NfcA: ${e.message}")
            }
        }

        if (techList.contains(Ndef::class.java.name)) {
            try {
                val ndef = Ndef.get(tag)
                ndef.connect()
                ndefType = ndef.type
                ndefWritable = ndef.isWritable
                ndefMaxSize = ndef.maxSize
                val message = ndef.ndefMessage ?: ndef.cachedNdefMessage
                ndefRecords = message?.records?.map { parseNdefRecord(it) } ?: emptyList()
                ndef.close()
            } catch (e: Exception) {
                notes.add("NDEF: ${e.message}")
            }
        } else if (techList.contains(NdefFormatable::class.java.name)) {
            notes.add("Метка пустая, поддерживает форматирование под NDEF")
        }

        if (techList.contains(IsoDep::class.java.name)) {
            try {
                val isoDep = IsoDep.get(tag)
                isoDep.connect()
                historicalBytes = isoDep.historicalBytes?.let { toHex(it) }
                hiLayerResponse = isoDep.hiLayerResponse?.let { toHex(it) }
                isoDep.close()
            } catch (e: Exception) {
                notes.add("IsoDep: ${e.message}")
            }
        }

        if (techList.contains(MifareClassic::class.java.name)) {
            try {
                val mifare = MifareClassic.get(tag)
                mifare.connect()
                mifareType = when (mifare.type) {
                    MifareClassic.TYPE_CLASSIC -> "MIFARE Classic"
                    MifareClassic.TYPE_PLUS -> "MIFARE Plus"
                    MifareClassic.TYPE_PRO -> "MIFARE Pro"
                    else -> "MIFARE (неизвестный тип)"
                }
                notes.add("$mifareType, секторов: ${mifare.sectorCount}, размер: ${mifare.size} байт")

                val dump = StringBuilder()
                var readableSectors = 0
                for (sector in 0 until mifare.sectorCount) {
                    var authed = false
                    for (key in DEFAULT_KEYS) {
                        try {
                            if (mifare.authenticateSectorWithKeyA(sector, key)) {
                                authed = true
                                break
                            }
                        } catch (e: Exception) { }
                        try {
                            if (mifare.authenticateSectorWithKeyB(sector, key)) {
                                authed = true
                                break
                            }
                        } catch (e: Exception) { }
                    }
                    dump.append("Сектор $sector: ")
                    if (authed) {
                        readableSectors++
                        val firstBlock = mifare.sectorToBlock(sector)
                        val blockCount = mifare.getBlockCountInSector(sector)
                        for (b in 0 until blockCount) {
                            try {
                                val block = mifare.readBlock(firstBlock + b)
                                dump.append(toHex(block)).append(" ")
                            } catch (e: Exception) {
                                dump.append("[ошибка чтения] ")
                            }
                        }
                    } else {
                        dump.append("[ключ неизвестен, стандартные ключи не подошли]")
                    }
                    dump.append("\n")
                }
                memoryDumpHex = dump.toString().trim()
                notes.add("Доступно для чтения стандартными ключами секторов: $readableSectors из ${mifare.sectorCount}")
                mifare.close()
            } catch (e: Exception) {
                notes.add("MifareClassic: ${e.message}")
            }
        }

        if (techList.contains(MifareUltralight::class.java.name)) {
            try {
                val ultralight = MifareUltralight.get(tag)
                ultralight.connect()
                mifareType = when (ultralight.type) {
                    MifareUltralight.TYPE_ULTRALIGHT -> "MIFARE Ultralight"
                    MifareUltralight.TYPE_ULTRALIGHT_C -> "MIFARE Ultralight C"
                    else -> "MIFARE Ultralight (неизвестный подтип)"
                }
                val dump = StringBuilder()
                var page = 0
                var continueReading = true
                while (continueReading && page < 64) {
                    try {
                        val pages = ultralight.readPages(page)
                        dump.append("Страницы $page-${page + 3}: ").append(toHex(pages)).append("\n")
                        page += 4
                    } catch (e: Exception) {
                        continueReading = false
                    }
                }
                memoryDumpHex = dump.toString().trim()
                ultralight.close()
            } catch (e: Exception) {
                notes.add("MifareUltralight: ${e.message}")
            }
        }

        if (techList.contains(NfcB::class.java.name)) {
            try {
                val nfcB = NfcB.get(tag)
                notes.add("NfcB applicationData: ${toHex(nfcB.applicationData)}, protocolInfo: ${toHex(nfcB.protocolInfo)}")
            } catch (e: Exception) { }
        }
        if (techList.contains(NfcF::class.java.name)) {
            try {
                val nfcF = NfcF.get(tag)
                notes.add("NfcF manufacturer: ${toHex(nfcF.manufacturer)}, systemCode: ${toHex(nfcF.systemCode)}")
            } catch (e: Exception) { }
        }
        if (techList.contains(NfcV::class.java.name)) {
            try {
                val nfcV = NfcV.get(tag)
                notes.add("NfcV dsfId: ${nfcV.dsfId}, responseFlags: ${nfcV.responseFlags}")
            } catch (e: Exception) { }
        }

        return TagData(
            timestamp = System.currentTimeMillis(),
            uid = uid,
            techList = techList.map { it.substringAfterLast('.') },
            atqa = atqa,
            sak = sak,
            historicalBytes = historicalBytes,
            hiLayerResponse = hiLayerResponse,
            ndefType = ndefType,
            ndefWritable = ndefWritable,
            ndefMaxSize = ndefMaxSize,
            ndefRecords = ndefRecords,
            mifareType = mifareType,
            memoryDumpHex = memoryDumpHex,
            note = notes.joinToString("\n").ifBlank { null }
        )
    }

    private fun parseNdefRecord(record: NdefRecord): NdefRecordInfo {
        val tnf = when (record.tnf) {
            NdefRecord.TNF_EMPTY -> "EMPTY"
            NdefRecord.TNF_WELL_KNOWN -> "WELL_KNOWN"
            NdefRecord.TNF_MIME_MEDIA -> "MIME"
            NdefRecord.TNF_ABSOLUTE_URI -> "ABSOLUTE_URI"
            NdefRecord.TNF_EXTERNAL_TYPE -> "EXTERNAL"
            NdefRecord.TNF_UNKNOWN -> "UNKNOWN"
            else -> "TNF_${record.tnf}"
        }
        val type = try {
            String(record.type, Charset.forName("US-ASCII"))
        } catch (e: Exception) {
            ""
        }
        var text: String? = null
        try {
            if (record.tnf == NdefRecord.TNF_WELL_KNOWN && type == "T") {
                val payload = record.payload
                val languageCodeLength = payload[0].toInt() and 0x3F
                val encoding = if (payload[0].toInt() and 0x80 != 0) "UTF-16" else "UTF-8"
                text = String(
                    payload,
                    1 + languageCodeLength,
                    payload.size - 1 - languageCodeLength,
                    Charset.forName(encoding)
                )
            } else if (record.tnf == NdefRecord.TNF_WELL_KNOWN && type == "U") {
                text = record.toUri()?.toString()
            } else if (record.tnf == NdefRecord.TNF_MIME_MEDIA) {
                text = String(record.payload, Charset.forName("UTF-8"))
            }
        } catch (e: Exception) {
            text = null
        }
        return NdefRecordInfo(
            tnf = tnf,
            type = type,
            payloadHex = toHex(record.payload),
            payloadText = text
        )
    }

    fun toHex(bytes: ByteArray): String = bytes.joinToString(" ") { String.format("%02X", it) }

    fun toHexCompact(bytes: ByteArray): String = bytes.joinToString("") { String.format("%02X", it) }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace(" ", "").replace(":", "").trim()
        require(clean.length % 2 == 0) { "Нечётная длина hex-строки" }
        val len = clean.length
        val data = ByteArray(len / 2)
        var i = 0
        while (i < len) {
            data[i / 2] = ((Character.digit(clean[i], 16) shl 4) + Character.digit(clean[i + 1], 16)).toByte()
            i += 2
        }
        return data
    }
}

package com.nfcscanner.app.nfc

import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import com.nfcscanner.app.storage.EmulationProfileStore

/**
 * Сервис эмуляции карты (Host Card Emulation).
 *
 * Поддерживает два режима активного профиля:
 *  - NDEF: полноценная эмуляция виртуальной NFC-метки Type 4 Tag — другое
 *    устройство (в т.ч. другой телефон) может прочитать текст/ссылку так же,
 *    как с обычной NDEF-метки. Это полностью штатная возможность Android.
 *  - APDU_REPLAY: сервис отвечает заранее захваченными в APDU-консоли
 *    парами команда→ответ. Работает только для простых карт без
 *    динамической криптографии — см. ограничения в README.
 *
 * ВАЖНО: Android HCE не умеет эмулировать MIFARE Classic и карты с
 * настоящей криптографической аутентификацией (большинство турникетов,
 * транспортных и пропускных систем) — платформа не даёт приложениям
 * управлять UID на уровне антиколлизии и не реализует Crypto1.
 */
class CardEmulationService : HostApduService() {

    companion object {
        private val SELECT_AID_NDEF = hexToBytesLocal("00A4040007D2760000850101")
        private val CC_FILE_ID = byteArrayOf(0xE1.toByte(), 0x03)
        private val NDEF_FILE_ID = byteArrayOf(0xE1.toByte(), 0x04)
        private val SW_OK = byteArrayOf(0x90.toByte(), 0x00)
        private val SW_FILE_NOT_FOUND = byteArrayOf(0x6A.toByte(), 0x82.toByte())
        private val SW_INS_NOT_SUPPORTED = byteArrayOf(0x6D.toByte(), 0x00)
        private val SW_WRONG_LENGTH = byteArrayOf(0x67.toByte(), 0x00)

        private fun hexToBytesLocal(hex: String): ByteArray {
            val len = hex.length
            val data = ByteArray(len / 2)
            var i = 0
            while (i < len) {
                data[i / 2] = ((Character.digit(hex[i], 16) shl 4) + Character.digit(hex[i + 1], 16)).toByte()
                i += 2
            }
            return data
        }
    }

    private enum class SelectedFile { NONE, CC, NDEF }
    private var selectedFile = SelectedFile.NONE
    private var ndefFileBytes: ByteArray = ByteArray(0)

    override fun processCommandApdu(commandApdu: ByteArray, extras: Bundle?): ByteArray {
        val store = EmulationProfileStore(this)
        val profile = store.getActiveProfile() ?: return SW_FILE_NOT_FOUND

        return when (profile.mode) {
            EmulationProfile.Mode.NDEF -> handleNdef(commandApdu, profile)
            EmulationProfile.Mode.APDU_REPLAY -> handleReplay(commandApdu, profile)
        }
    }

    private fun handleNdef(commandApdu: ByteArray, profile: EmulationProfile): ByteArray {
        if (commandApdu.size < 4) return SW_WRONG_LENGTH
        val ins = commandApdu[1]

        if (ins == 0xA4.toByte()) {
            val p1 = commandApdu[2]
            return when {
                commandApdu.contentEquals(SELECT_AID_NDEF) -> {
                    selectedFile = SelectedFile.NONE
                    SW_OK
                }
                p1 == 0x00.toByte() && commandApdu.size >= 7 -> {
                    val fileId = commandApdu.copyOfRange(5, 7)
                    when {
                        fileId.contentEquals(CC_FILE_ID) -> {
                            selectedFile = SelectedFile.CC
                            SW_OK
                        }
                        fileId.contentEquals(NDEF_FILE_ID) -> {
                            ndefFileBytes = buildNdefFile(profile)
                            selectedFile = SelectedFile.NDEF
                            SW_OK
                        }
                        else -> SW_FILE_NOT_FOUND
                    }
                }
                else -> SW_FILE_NOT_FOUND
            }
        }

        if (ins == 0xB0.toByte()) {
            val offset = ((commandApdu[2].toInt() and 0xFF) shl 8) or (commandApdu[3].toInt() and 0xFF)
            val le = if (commandApdu.size > 4) commandApdu[4].toInt() and 0xFF else 0
            val length = if (le == 0) 256 else le

            val source = when (selectedFile) {
                SelectedFile.CC -> buildCapabilityContainer()
                SelectedFile.NDEF -> ndefFileBytes
                else -> return SW_FILE_NOT_FOUND
            }

            if (offset >= source.size) return SW_WRONG_LENGTH
            val end = minOf(offset + length, source.size)
            val chunk = source.copyOfRange(offset, end)
            return chunk + SW_OK
        }

        return SW_INS_NOT_SUPPORTED
    }

    private fun buildCapabilityContainer(): ByteArray {
        return byteArrayOf(
            0x00, 0x0F,
            0x20,
            0x00, 0x3B,
            0x00, 0x34,
            0x04,
            0x06,
            0xE1.toByte(), 0x04,
            0x00, 0xFF.toByte(),
            0x00,
            0x00
        )
    }

    private fun buildNdefFile(profile: EmulationProfile): ByteArray {
        val content = profile.ndefText ?: ""
        val record = if (profile.ndefIsUri) {
            NdefRecord.createUri(content)
        } else {
            NdefRecord.createTextRecord("ru", content)
        }
        val message = NdefMessage(arrayOf(record))
        val payload = message.toByteArray()
        val nlen = payload.size
        val header = byteArrayOf(((nlen shr 8) and 0xFF).toByte(), (nlen and 0xFF).toByte())
        return header + payload
    }

    private fun handleReplay(commandApdu: ByteArray, profile: EmulationProfile): ByteArray {
        val cmdHex = NfcParser.toHexCompact(commandApdu)
        val match = profile.capturedApdus.firstOrNull { it.first.equals(cmdHex, ignoreCase = true) }
        if (match != null) {
            return try {
                NfcParser.hexToBytes(match.second)
            } catch (e: Exception) {
                SW_FILE_NOT_FOUND
            }
        }
        return SW_FILE_NOT_FOUND
    }

    override fun onDeactivated(reason: Int) {
        selectedFile = SelectedFile.NONE
    }
}

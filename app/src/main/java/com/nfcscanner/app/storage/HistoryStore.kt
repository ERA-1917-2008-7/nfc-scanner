package com.nfcscanner.app.storage

import android.content.Context
import com.nfcscanner.app.nfc.TagData
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream

/**
 * Простое файловое хранилище истории сканирований (Java-сериализация,
 * без лишних зависимостей). Хранит последние 200 записей.
 */
class HistoryStore(context: Context) {

    private val file = File(context.filesDir, "nfc_history.dat")

    @Suppress("UNCHECKED_CAST")
    private fun load(): MutableList<TagData> {
        if (!file.exists()) return mutableListOf()
        return try {
            ObjectInputStream(file.inputStream()).use {
                it.readObject() as MutableList<TagData>
            }
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    private fun save(list: MutableList<TagData>) {
        ObjectOutputStream(file.outputStream()).use {
            it.writeObject(list)
        }
    }

    fun getAll(): List<TagData> = load().sortedByDescending { it.timestamp }

    fun add(data: TagData) {
        val list = load()
        list.add(0, data)
        while (list.size > 200) {
            list.removeAt(list.size - 1)
        }
        save(list)
    }

    fun clear() {
        save(mutableListOf())
    }
}

package com.nfcscanner.app.storage

import android.content.Context
import com.nfcscanner.app.nfc.EmulationProfile
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream

/**
 * Хранилище профилей эмуляции + id текущего активного профиля.
 * Профиль читается сервисом CardEmulationService на каждую команду APDU,
 * поэтому хранение в простом файле (а не в памяти) обязательно — сервис
 * может быть поднят системой в отдельном процессе/времени жизни.
 */
class EmulationProfileStore(context: Context) {

    private val file = File(context.filesDir, "nfc_profiles.dat")
    private val prefs = context.getSharedPreferences("nfc_scanner_prefs", Context.MODE_PRIVATE)

    @Suppress("UNCHECKED_CAST")
    fun getAll(): MutableList<EmulationProfile> {
        if (!file.exists()) return mutableListOf()
        return try {
            ObjectInputStream(file.inputStream()).use {
                it.readObject() as MutableList<EmulationProfile>
            }
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    private fun save(list: MutableList<EmulationProfile>) {
        ObjectOutputStream(file.outputStream()).use {
            it.writeObject(list)
        }
    }

    fun add(profile: EmulationProfile) {
        val list = getAll()
        list.add(profile)
        save(list)
    }

    fun delete(id: String) {
        val list = getAll()
        list.removeAll { it.id == id }
        save(list)
        if (getActiveProfileId() == id) {
            setActiveProfileId(null)
        }
    }

    fun getById(id: String): EmulationProfile? = getAll().find { it.id == id }

    fun getActiveProfileId(): String? = prefs.getString("active_profile_id", null)

    fun setActiveProfileId(id: String?) {
        prefs.edit().putString("active_profile_id", id).apply()
    }

    fun getActiveProfile(): EmulationProfile? {
        val id = getActiveProfileId() ?: return null
        return getById(id)
    }
}

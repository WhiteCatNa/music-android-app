package com.example.freemusic.data

import android.content.Context

class SharedPrefsLibraryStorage(context: Context) : LibraryStorage {
    private val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)

    override fun getStringSet(key: String, default: Set<String>): Set<String> =
        prefs.getStringSet(key, default).orEmpty()

    override fun putStringSet(key: String, value: Set<String>) {
        prefs.edit().putStringSet(key, value).apply()
    }
}

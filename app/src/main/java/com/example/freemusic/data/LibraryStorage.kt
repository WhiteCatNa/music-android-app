package com.example.freemusic.data

interface LibraryStorage {
    fun getStringSet(key: String, default: Set<String>): Set<String>
    fun putStringSet(key: String, value: Set<String>)
}

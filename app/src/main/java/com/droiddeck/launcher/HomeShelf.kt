package com.droiddeck.launcher

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object HomeShelf {
    private const val PREFS = "home_launcher"
    private const val KEY = "shelf_apps"
    var keys by mutableStateOf<Set<String>>(emptySet())
        private set
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        keys = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY, emptySet()).orEmpty().toSet()
    }

    fun add(context: Context, key: String) = update(context, keys + key)
    fun remove(context: Context, key: String) = update(context, keys - key)
    private fun update(context: Context, next: Set<String>) {
        keys = next
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(KEY, next).apply()
    }
}

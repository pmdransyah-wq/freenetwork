package com.freenetwork.app

import android.content.Context

class PreferencesManager(context: Context) {
    private val p = context.getSharedPreferences("freenetwork", Context.MODE_PRIVATE)
    fun get(key: String, def: String = "") = p.getString(key, def) ?: def
    fun set(key: String, value: String) = p.edit().putString(key, value).apply()
    var bypass: Set<String>
        get() = p.getStringSet("bypass", emptySet())!!.toSet()
        set(v) = p.edit().putStringSet("bypass", v).apply()
}

package com.drunkbatya.drunksettings.xposed.preferences

import android.content.SharedPreferences
import com.drunkbatya.drunksettings.xposed.ModuleLog

class ModulePreferences(private val log: ModuleLog) {
    @Volatile
    var settings = ModuleSettings()
        private set

    private var prefs: SharedPreferences? = null

    private val changeListener = SharedPreferences.OnSharedPreferenceChangeListener { shared, key ->
        if (shared != null) {
            sync(shared)
            log.verbose("settings changed, key: $key")
        }
    }

    fun attach(prefs: SharedPreferences) {
        this.prefs = prefs
        sync(prefs)
        prefs.registerOnSharedPreferenceChangeListener(changeListener)
    }

    fun detach() {
        prefs?.unregisterOnSharedPreferenceChangeListener(changeListener)
        prefs = null
    }

    private fun sync(prefs: SharedPreferences) {
        val current = ModuleSettings.from(prefs)
        settings = current
        log.verboseEnabled = current.verboseLogging
        log.verbose("settings: $current")
    }
}

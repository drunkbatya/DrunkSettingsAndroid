package com.drunkbatya.drunksettings.xposed.features

import com.drunkbatya.drunksettings.xposed.ModuleLog
import com.drunkbatya.drunksettings.xposed.hooks.HookInstaller
import com.drunkbatya.drunksettings.xposed.hooks.SystemContext
import com.drunkbatya.drunksettings.xposed.preferences.ModulePreferences
import com.drunkbatya.drunksettings.xposed.preferences.ModuleSettings

class FeatureEnvironment(
    val hooks: HookInstaller,
    val preferences: ModulePreferences,
    val log: ModuleLog,
    val systemContext: SystemContext,
) {
    val settings: ModuleSettings
        get() = preferences.settings
}

interface ModuleFeature {
    fun install(classLoader: ClassLoader)

    fun release() {}
}

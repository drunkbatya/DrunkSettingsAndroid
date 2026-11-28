package com.drunkbatya.drunksettings.xposed

import android.util.Log
import io.github.libxposed.api.XposedInterface

class ModuleLog(private val xposed: XposedInterface) {
    @Volatile
    var verboseEnabled = false

    fun info(message: String) {
        Log.i(TAG, message)
        xposed.log(Log.INFO, TAG, message)
    }

    fun verbose(message: String) {
        if (verboseEnabled) {
            info(message)
        }
    }

    companion object {
        private const val TAG = "DrunkSettings"
    }
}

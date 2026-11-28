package com.drunkbatya.drunksettings.xposed.hooks

import android.content.Context

class SystemContext {
    @Volatile
    private var cached: Context? = null

    fun get(): Context? {
        cached?.let { return it }
        val context = runCatching {
            val activityThreadClass = Class.forName("android.app.ActivityThread")
            val activityThread = activityThreadClass.getMethod("currentActivityThread").invoke(null)
                ?: return null
            activityThreadClass.getMethod("getSystemContext").invoke(activityThread) as? Context
        }.getOrNull() ?: return null
        cached = context
        return context
    }
}

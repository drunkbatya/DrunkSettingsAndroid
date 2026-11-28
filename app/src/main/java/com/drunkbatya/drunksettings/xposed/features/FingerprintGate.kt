package com.drunkbatya.drunksettings.xposed.features

import android.content.Context
import android.os.PowerManager
import com.drunkbatya.drunksettings.xposed.hooks.Reflection
import io.github.libxposed.api.XposedInterface.Chain

class FingerprintGate(private val env: FeatureEnvironment) : ModuleFeature {
    override fun install(classLoader: ClassLoader) {
        val monitorClass = env.hooks.findClass(MONITOR_CLASS, classLoader) ?: return
        env.hooks.hookAll(monitorClass, "shouldListenForFingerprint") { onShouldListenForFingerprint(it) }
    }

    private fun onShouldListenForFingerprint(chain: Chain): Any? {
        if (!env.settings.fingerprintScreenOnOnly) {
            return chain.proceed()
        }
        if (isScreenInteractive(chain.thisObject) == false) {
            env.log.verbose("fingerprint listen suppressed: screen off")
            return false
        }
        return chain.proceed()
    }

    private fun isScreenInteractive(monitor: Any?): Boolean? {
        Reflection.readBooleanField(monitor, "mDeviceInteractive")?.let { return it }
        val context = Reflection.readContextField(monitor) ?: return null
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return powerManager?.isInteractive
    }

    companion object {
        private const val MONITOR_CLASS = "com.android.keyguard.KeyguardUpdateMonitor"
    }
}

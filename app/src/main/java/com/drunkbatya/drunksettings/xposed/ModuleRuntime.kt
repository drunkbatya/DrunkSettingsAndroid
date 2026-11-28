package com.drunkbatya.drunksettings.xposed

import com.drunkbatya.drunksettings.data.SettingsKeys
import com.drunkbatya.drunksettings.xposed.features.FeatureEnvironment
import com.drunkbatya.drunksettings.xposed.features.FingerprintGate
import com.drunkbatya.drunksettings.xposed.features.ForceStopOnLeave
import com.drunkbatya.drunksettings.xposed.features.KeyInterception
import com.drunkbatya.drunksettings.xposed.features.ModuleFeature
import com.drunkbatya.drunksettings.xposed.features.NotificationAttention
import com.drunkbatya.drunksettings.xposed.features.NotificationStatusSpoof
import com.drunkbatya.drunksettings.xposed.features.ScreenshotDetectionBlock
import com.drunkbatya.drunksettings.xposed.features.SecureLayerCapture
import com.drunkbatya.drunksettings.xposed.hooks.HookInstaller
import com.drunkbatya.drunksettings.xposed.hooks.SystemContext
import com.drunkbatya.drunksettings.xposed.preferences.ModulePreferences
import io.github.libxposed.api.XposedInterface

enum class TargetProcess {
    SYSTEM_SERVER,
    SYSTEM_UI,
}

class ModuleRuntime(
    private val xposed: XposedInterface,
    val targetProcess: TargetProcess,
    val classLoader: ClassLoader,
    private val log: ModuleLog,
) {
    private val preferences = ModulePreferences(log)
    private val hooks = HookInstaller(xposed, log)
    private val env = FeatureEnvironment(hooks, preferences, log, SystemContext())
    private val features: List<ModuleFeature> = when (targetProcess) {
        TargetProcess.SYSTEM_SERVER -> listOf(
            NotificationAttention(env),
            KeyInterception(env),
            NotificationStatusSpoof(env),
            ScreenshotDetectionBlock(env),
            SecureLayerCapture(env),
            ForceStopOnLeave(env),
        )
        TargetProcess.SYSTEM_UI -> listOf(
            FingerprintGate(env),
        )
    }

    val hookIds: Set<String>
        get() = hooks.hookIds

    fun start() {
        log.info("starting in $targetProcess")
        preferences.attach(xposed.getRemotePreferences(SettingsKeys.PREFS_NAME))
        for (feature in features) {
            try {
                feature.install(classLoader)
            } catch (e: Throwable) {
                log.info("install failed: ${feature.javaClass.simpleName}: $e")
            }
        }
    }

    fun release() {
        for (feature in features) {
            try {
                feature.release()
            } catch (e: Throwable) {
                log.info("release failed: ${feature.javaClass.simpleName}: $e")
            }
        }
        preferences.detach()
        log.info("released in $targetProcess")
    }
}

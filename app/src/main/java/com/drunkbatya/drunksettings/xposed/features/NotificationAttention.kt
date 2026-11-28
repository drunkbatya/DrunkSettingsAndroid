package com.drunkbatya.drunksettings.xposed.features

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.os.VibrationEffect
import com.drunkbatya.drunksettings.xposed.hooks.Reflection
import io.github.libxposed.api.XposedInterface.Chain
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

class NotificationAttention(private val env: FeatureEnvironment) : ModuleFeature {
    private val lastAlertByPackage = ConcurrentHashMap<String, Long>()

    override fun install(classLoader: ClassLoader) {
        val helperClass = env.hooks.findClass(HELPER_CLASS, classLoader) ?: return
        env.hooks.hookAll(helperClass, "playSound") { onSound(it) }
        env.hooks.hookAll(helperClass, "playVibration") { onVibration(it) }
        env.hooks.hookAll(helperClass, "canShowLightsLocked") { onBlink(it) }
    }

    private fun onSound(chain: Chain): Any? {
        val packageName = notificationPackage(chain) ?: return chain.proceed()
        if (isRateLimited(packageName)) {
            env.log.info("muting sound for $packageName, reason: rateLimit")
            return false
        }
        if (env.settings.doNotFadeOutMusic && isMusicPlaying(chain.thisObject)) {
            env.log.info("replacing sound for $packageName with vibration, reason: musicPlaying")
            vibrateInsteadOfSound(chain)
            return false
        }
        lastAlertByPackage[packageName] = SystemClock.elapsedRealtime()
        return chain.proceed()
    }

    private fun onVibration(chain: Chain): Any? {
        val packageName = notificationPackage(chain) ?: return chain.proceed()
        if (isRateLimited(packageName)) {
            env.log.info("muting vibration for $packageName, reason: rateLimit")
            return false
        }
        lastAlertByPackage[packageName] = SystemClock.elapsedRealtime()
        return chain.proceed()
    }

    private fun onBlink(chain: Chain): Any? {
        if (!env.settings.muteBlinkWithSound) {
            return chain.proceed()
        }
        val packageName = notificationPackage(chain) ?: return chain.proceed()
        if (isRateLimited(packageName)) {
            env.log.info("muting blink for $packageName, reason: rateLimit")
            return false
        }
        if (env.settings.doNotFadeOutMusic && isMusicPlaying(chain.thisObject)) {
            env.log.info("muting blink for $packageName, reason: musicPlaying")
            return false
        }
        lastAlertByPackage[packageName] = SystemClock.elapsedRealtime()
        return chain.proceed()
    }

    private fun notificationPackage(chain: Chain): String? {
        val method = chain.executable as? Method
        if (method == null || !method.returnsBoolean()) {
            env.log.info("unexpected signature: ${chain.executable}")
            return null
        }
        val record = notificationRecord(chain) ?: return null
        val notification = Reflection.invokeNoArgs(record, "getSbn") ?: Reflection.readField(record, "sbn")
            ?: return null
        return Reflection.invokeNoArgs(notification, "getPackageName") as? String
    }

    private fun notificationRecord(chain: Chain): Any? {
        return chain.args.firstOrNull { it != null && it.javaClass.name.endsWith("NotificationRecord") }
    }

    private fun isRateLimited(packageName: String): Boolean {
        val intervalSeconds = env.settings.minSoundIntervalSeconds(packageName)
        if (intervalSeconds <= 0) {
            return false
        }
        val lastAlert = lastAlertByPackage[packageName] ?: return false
        return SystemClock.elapsedRealtime() - lastAlert < intervalSeconds * 1000L
    }

    private fun isMusicPlaying(helper: Any?): Boolean {
        val context = Reflection.readContextField(helper) ?: env.systemContext.get() ?: return false
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return audioManager.isMusicActive
    }

    private fun vibrateInsteadOfSound(chain: Chain) {
        val helper = chain.thisObject ?: return
        val record = notificationRecord(chain) ?: return
        if (Reflection.invokeNoArgs(record, "getVibration") is VibrationEffect) {
            return
        }
        val playVibration = helper.javaClass.declaredMethods.firstOrNull {
            it.name == "playVibration" && it.parameterTypes.size == 3
        } ?: return
        runCatching {
            playVibration.isAccessible = true
            playVibration.invoke(helper, record, VibrationEffect.createOneShot(500, 255), false)
        }.onFailure { env.log.info("playVibration failed: ${it.message}") }
    }

    private fun Method.returnsBoolean(): Boolean {
        return returnType == Boolean::class.javaPrimitiveType || returnType == java.lang.Boolean::class.java
    }

    companion object {
        private const val HELPER_CLASS = "com.android.server.notification.NotificationAttentionHelper"
    }
}

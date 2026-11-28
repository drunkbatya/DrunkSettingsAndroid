package com.drunkbatya.drunksettings.xposed.features

import android.view.KeyEvent
import com.drunkbatya.drunksettings.xposed.hooks.Reflection
import io.github.libxposed.api.XposedInterface.Chain

class KeyInterception(private val env: FeatureEnvironment) : ModuleFeature {
    private val flashlight = PowerButtonFlashlight(env.log)

    override fun install(classLoader: ClassLoader) {
        val policyClass = env.hooks.findClass(POLICY_CLASS, classLoader) ?: return
        env.hooks.hookAll(policyClass, "interceptKeyBeforeQueueing") { onInterceptKeyBeforeQueueing(it) }
    }

    override fun release() {
        flashlight.release()
    }

    private fun onInterceptKeyBeforeQueueing(chain: Chain): Any? {
        val event = chain.args.firstOrNull { it is KeyEvent } as? KeyEvent ?: return chain.proceed()
        return when (event.keyCode) {
            KeyEvent.KEYCODE_POWER -> onPowerKey(chain, event)
            in HEADSET_KEYCODES -> onHeadsetKey(chain, event)
            else -> chain.proceed()
        }
    }

    private fun onPowerKey(chain: Chain, event: KeyEvent): Any? {
        if (!env.settings.powerToggleFlashlight) {
            return chain.proceed()
        }
        val context = Reflection.readContextField(chain.thisObject) ?: env.systemContext.get()
        return flashlight.onPowerKey(event, context) ?: chain.proceed()
    }

    private fun onHeadsetKey(chain: Chain, event: KeyEvent): Any? {
        if (!env.settings.swallowHeadsetButton) {
            return chain.proceed()
        }
        env.log.verbose(
            "headset key: code=${event.keyCode} device=${event.deviceId} " +
                "source=${event.source} action=${event.action}"
        )
        if (event.deviceId < 0) {
            return chain.proceed()
        }
        env.log.info("swallowing wired headset key: code=${event.keyCode} device=${event.deviceId}")
        return PASS_TO_USER_NONE
    }

    companion object {
        private const val POLICY_CLASS = "com.android.server.policy.PhoneWindowManager"
        private const val PASS_TO_USER_NONE = 0
        private val HEADSET_KEYCODES = setOf(
            KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_MEDIA_STOP,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            KeyEvent.KEYCODE_MEDIA_REWIND,
        )
    }
}

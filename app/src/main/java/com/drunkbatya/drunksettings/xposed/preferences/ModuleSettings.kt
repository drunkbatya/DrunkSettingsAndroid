package com.drunkbatya.drunksettings.xposed.preferences

import android.content.SharedPreferences
import com.drunkbatya.drunksettings.data.NotifDetectMode
import com.drunkbatya.drunksettings.data.SettingsKeys

data class ModuleSettings(
    val minSoundIntervalSeconds: Int = SettingsKeys.DEFAULT_MIN_SOUND,
    val appMinSoundIntervalSeconds: Map<String, Int> = emptyMap(),
    val doNotFadeOutMusic: Boolean = false,
    val muteBlinkWithSound: Boolean = false,
    val verboseLogging: Boolean = false,
    val swallowHeadsetButton: Boolean = false,
    val notifDetectMode: NotifDetectMode = NotifDetectMode.DEFAULT,
    val appNotifDetectModes: Map<String, NotifDetectMode> = emptyMap(),
    val screenshotDetectionBlocked: Boolean = false,
    val appScreenshotDetectionBlocked: Map<String, Boolean> = emptyMap(),
    val captureSecureLayers: Boolean = false,
    val fingerprintScreenOnOnly: Boolean = false,
    val powerToggleFlashlight: Boolean = false,
    val forceStopPackages: Set<String> = emptySet(),
) {
    fun minSoundIntervalSeconds(packageName: String): Int {
        return appMinSoundIntervalSeconds[packageName] ?: minSoundIntervalSeconds
    }

    fun notifDetectMode(packageName: String): NotifDetectMode {
        return appNotifDetectModes[packageName] ?: notifDetectMode
    }

    fun isScreenshotDetectionBlocked(packageName: String): Boolean {
        return appScreenshotDetectionBlocked[packageName] ?: screenshotDetectionBlocked
    }

    fun isForceStopOnLeave(packageName: String): Boolean {
        return packageName in forceStopPackages
    }

    companion object {
        fun from(prefs: SharedPreferences): ModuleSettings {
            val entries = prefs.all
            return ModuleSettings(
                minSoundIntervalSeconds = entries.int(SettingsKeys.GENERAL_MIN_SOUND, SettingsKeys.DEFAULT_MIN_SOUND),
                appMinSoundIntervalSeconds = entries.byPackage<Int>(SettingsKeys.APP_MIN_SOUND_PREFIX),
                doNotFadeOutMusic = entries.boolean(SettingsKeys.GENERAL_DO_NOT_FADE_OUT),
                muteBlinkWithSound = entries.boolean(SettingsKeys.DEBUG_ALSO_MUTE_BLINK),
                verboseLogging = entries.boolean(SettingsKeys.DEBUG_VERBOSE_LOGGING),
                swallowHeadsetButton = entries.boolean(SettingsKeys.SWALLOW_HEADSET_BUTTON),
                notifDetectMode = NotifDetectMode.fromStorage(entries[SettingsKeys.NOTIF_DETECT_MODE] as? String),
                appNotifDetectModes = entries.byPackage<String>(SettingsKeys.NOTIF_DETECT_APP_PREFIX)
                    .mapValues { NotifDetectMode.fromStorage(it.value) },
                screenshotDetectionBlocked = entries.boolean(SettingsKeys.SCREENSHOT_BLOCK),
                appScreenshotDetectionBlocked = entries.byPackage<Boolean>(SettingsKeys.SCREENSHOT_BLOCK_APP_PREFIX),
                captureSecureLayers = entries.boolean(SettingsKeys.CAPTURE_SECURE_LAYERS),
                fingerprintScreenOnOnly = entries.boolean(SettingsKeys.FINGERPRINT_SCREEN_ON_ONLY),
                powerToggleFlashlight = entries.boolean(SettingsKeys.POWER_TOGGLE_FLASHLIGHT),
                forceStopPackages = entries.byPackage<Boolean>(SettingsKeys.FORCE_STOP_APP_PREFIX)
                    .filterValues { it }
                    .keys,
            )
        }

        private fun Map<String, *>.boolean(key: String): Boolean = this[key] as? Boolean ?: false

        private fun Map<String, *>.int(key: String, default: Int): Int = this[key] as? Int ?: default

        private inline fun <reified T> Map<String, *>.byPackage(prefix: String): Map<String, T> {
            val values = HashMap<String, T>()
            for ((key, value) in this) {
                if (key.startsWith(prefix) && value is T) {
                    values[key.removePrefix(prefix)] = value
                }
            }
            return values
        }
    }
}

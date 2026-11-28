package com.drunkbatya.drunksettings.xposed.features

import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Binder
import android.os.Parcel
import android.os.Process
import com.drunkbatya.drunksettings.data.NotifDetectMode
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedInterface.Chain

class NotificationStatusSpoof(private val env: FeatureEnvironment) : ModuleFeature {
    @Volatile
    private var serviceHooksInstalled = false

    override fun install(classLoader: ClassLoader) {
        val serviceManagerClass = env.hooks.findClass(SERVICE_MANAGER_CLASS, classLoader) ?: return
        val publishedService = runCatching {
            serviceManagerClass.getMethod("checkService", String::class.java).invoke(null, SERVICE_NAME)
        }.getOrNull()
        if (publishedService != null) {
            installServiceHooks(publishedService.javaClass)
            return
        }
        env.hooks.hookAll(serviceManagerClass, "addService") { onAddService(it) }
    }

    private fun onAddService(chain: Chain): Any? {
        if (serviceHooksInstalled || chain.args.firstOrNull { it is String } != SERVICE_NAME) {
            return chain.proceed()
        }
        val binder = chain.args.getOrNull(1) ?: return chain.proceed()
        installServiceHooks(binder.javaClass)
        return chain.proceed()
    }

    private fun installServiceHooks(stubClass: Class<*>) {
        serviceHooksInstalled = true
        env.log.info("notification service: ${stubClass.name}")
        val enabledHooker = XposedInterface.Hooker { onAreNotificationsEnabled(it) }
        val channelHooker = XposedInterface.Hooker { onNotificationChannel(it) }
        env.hooks.hookAll(stubClass, "areNotificationsEnabled", enabledHooker)
        env.hooks.hookAll(stubClass, "areNotificationsEnabledForPackage", enabledHooker)
        env.hooks.hookAll(stubClass, "getNotificationChannel", channelHooker)
        env.hooks.hookAll(stubClass, "getNotificationChannelForPackage", channelHooker)
    }

    private fun isExternalCaller(): Boolean {
        return Binder.getCallingPid() != Process.myPid()
    }

    private fun onAreNotificationsEnabled(chain: Chain): Any? {
        if (!isExternalCaller()) {
            return chain.proceed()
        }
        val packageName = chain.args.firstOrNull { it is String } as? String ?: return chain.proceed()
        return when (env.settings.notifDetectMode(packageName)) {
            NotifDetectMode.FAKE_ON -> {
                env.log.info("notif detect: faking ENABLED for $packageName")
                true
            }
            NotifDetectMode.FAKE_OFF -> {
                env.log.info("notif detect: faking DISABLED for $packageName")
                false
            }
            NotifDetectMode.DIRECT -> chain.proceed()
        }
    }

    private fun onNotificationChannel(chain: Chain): Any? {
        val result = chain.proceed()
        if (!isExternalCaller()) {
            return result
        }
        val channel = result as? NotificationChannel ?: return result
        val packageName = chain.args.firstOrNull { it is String } as? String ?: return result
        val importance = channel.importance
        val targetImportance = when (env.settings.notifDetectMode(packageName)) {
            NotifDetectMode.FAKE_ON -> NotificationManager.IMPORTANCE_DEFAULT.takeIf {
                importance == NotificationManager.IMPORTANCE_NONE
            }
            NotifDetectMode.FAKE_OFF -> NotificationManager.IMPORTANCE_NONE.takeIf {
                importance != NotificationManager.IMPORTANCE_NONE
            }
            NotifDetectMode.DIRECT -> null
        } ?: return result
        val spoofed = detachedCopy(channel) ?: return result
        spoofed.importance = targetImportance
        env.log.info("notif detect: channel importance $importance -> $targetImportance for $packageName")
        return spoofed
    }

    private fun detachedCopy(channel: NotificationChannel): NotificationChannel? {
        val parcel = Parcel.obtain()
        return try {
            channel.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            NotificationChannel.CREATOR.createFromParcel(parcel)
        } catch (e: Throwable) {
            env.log.info("NotificationChannel copy failed: ${e.message}")
            null
        } finally {
            parcel.recycle()
        }
    }

    companion object {
        private const val SERVICE_MANAGER_CLASS = "android.os.ServiceManager"
        private const val SERVICE_NAME = "notification"
    }
}

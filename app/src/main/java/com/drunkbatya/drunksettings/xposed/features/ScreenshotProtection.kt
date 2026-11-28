package com.drunkbatya.drunksettings.xposed.features

import android.net.Uri
import android.os.Binder
import com.drunkbatya.drunksettings.xposed.hooks.Reflection
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedInterface.Chain

class ScreenshotDetectionBlock(private val env: FeatureEnvironment) : ModuleFeature {
    override fun install(classLoader: ClassLoader) {
        env.hooks.findClass(ACTIVITY_RECORD_CLASS, classLoader)?.let { activityRecordClass ->
            val hooker = XposedInterface.Hooker { onScreenCaptureObserver(it) }
            env.hooks.hookAll(activityRecordClass, "registerCaptureObserver", hooker)
            env.hooks.hookAll(activityRecordClass, "reportScreenCaptured", hooker)
        }
        env.hooks.findClass(CONTENT_SERVICE_CLASS, classLoader)?.let { contentServiceClass ->
            env.hooks.hookAll(contentServiceClass, "registerContentObserver") { onRegisterContentObserver(it) }
        }
    }

    private fun onScreenCaptureObserver(chain: Chain): Any? {
        val packageName = activityPackageName(chain.thisObject) ?: return chain.proceed()
        env.log.verbose("screen capture hook for $packageName via ${chain.executable}")
        if (env.settings.isScreenshotDetectionBlocked(packageName)) {
            env.log.info("blocking screenshot detection for $packageName")
            return null
        }
        return chain.proceed()
    }

    private fun onRegisterContentObserver(chain: Chain): Any? {
        val uri = chain.args.firstOrNull { it is Uri } as? Uri ?: return chain.proceed()
        if (!isMediaStoreImagesUri(uri)) {
            return chain.proceed()
        }
        val uid = Binder.getCallingUid()
        val context = Reflection.readContextField(chain.thisObject) ?: env.systemContext.get()
            ?: return chain.proceed()
        val packages = context.packageManager.getPackagesForUid(uid) ?: return chain.proceed()
        val blocked = packages.firstOrNull { env.settings.isScreenshotDetectionBlocked(it) }
        env.log.verbose(
            "registerContentObserver media uri=$uri uid=$uid pkgs=${packages.joinToString()} blocked=$blocked"
        )
        if (blocked != null) {
            env.log.info("blocking MediaStore screenshot observer for $blocked (uid=$uid)")
            return null
        }
        return chain.proceed()
    }

    private fun activityPackageName(activityRecord: Any?): String? {
        (Reflection.readField(activityRecord, "packageName") as? String)?.let { return it }
        val component = Reflection.readField(activityRecord, "mActivityComponent") ?: return null
        return Reflection.invokeNoArgs(component, "getPackageName") as? String
    }

    private fun isMediaStoreImagesUri(uri: Uri): Boolean {
        val authority = uri.authority ?: return false
        if (authority != MEDIA_AUTHORITY && !authority.endsWith("@$MEDIA_AUTHORITY")) {
            return false
        }
        val path = uri.path ?: return false
        return path.contains("image")
    }

    companion object {
        private const val ACTIVITY_RECORD_CLASS = "com.android.server.wm.ActivityRecord"
        private const val CONTENT_SERVICE_CLASS = "com.android.server.content.ContentService"
        private const val MEDIA_AUTHORITY = "media"
    }
}

class SecureLayerCapture(private val env: FeatureEnvironment) : ModuleFeature {
    override fun install(classLoader: ClassLoader) {
        val windowManagerClass = env.hooks.findClass(WINDOW_MANAGER_CLASS, classLoader) ?: return
        env.hooks.hookAll(windowManagerClass, "captureDisplay") { onCaptureDisplay(it) }
    }

    private fun onCaptureDisplay(chain: Chain): Any? {
        if (!env.settings.captureSecureLayers) {
            return chain.proceed()
        }
        val captureArgs = chain.args.firstOrNull { it != null && it.javaClass.name.endsWith("CaptureArgs") }
        if (captureArgs == null) {
            env.log.verbose("captureDisplay without CaptureArgs")
            return chain.proceed()
        }
        val applied = Reflection.writeBooleanField(captureArgs, "mCaptureSecureLayers", true)
        env.log.verbose("captureDisplay: captureSecureLayers=true applied=$applied")
        return chain.proceed()
    }

    companion object {
        private const val WINDOW_MANAGER_CLASS = "com.android.server.wm.WindowManagerService"
    }
}

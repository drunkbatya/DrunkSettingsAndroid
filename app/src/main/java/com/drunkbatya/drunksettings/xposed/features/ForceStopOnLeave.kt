package com.drunkbatya.drunksettings.xposed.features

import android.app.ActivityManager
import android.app.TaskInfo
import android.os.Handler
import android.os.HandlerThread
import com.drunkbatya.drunksettings.xposed.hooks.Reflection
import io.github.libxposed.api.XposedInterface.Chain

class ForceStopOnLeave(private val env: FeatureEnvironment) : ModuleFeature {
    private val handlerThread = HandlerThread("DrunkSettings.ForceStop").apply { start() }
    private val handler = Handler(handlerThread.looper)
    private val frontPackagesByDisplay = HashMap<Int, Set<UserPackage>>()

    override fun install(classLoader: ClassLoader) {
        val controllerClass = env.hooks.findClass(CONTROLLER_CLASS, classLoader) ?: return
        env.hooks.hookAll(controllerClass, "notifyTaskMovedToFront") { onTaskMovedToFront(it) }
        handler.post { seedFrontTasks() }
    }

    override fun release() {
        handler.removeCallbacksAndMessages(null)
        handlerThread.quitSafely()
    }

    private fun onTaskMovedToFront(chain: Chain): Any? {
        val frontTask = (chain.args.firstOrNull() as? TaskInfo)?.let { FrontTask.from(it) }
        if (frontTask != null) {
            handler.post { onFrontTaskChanged(frontTask) }
        }
        return chain.proceed()
    }

    private fun onFrontTaskChanged(frontTask: FrontTask) {
        if (frontTask.activityType in OVERLAY_ACTIVITY_TYPES) {
            env.log.verbose("force-stop: overlay task to front ignored, type=${frontTask.activityType}")
            return
        }
        val previous = frontPackagesByDisplay.put(frontTask.displayId, frontTask.packages).orEmpty()
        for (app in previous) {
            if (app !in frontTask.packages) {
                stopIfLeft(app)
            }
        }
    }

    private fun stopIfLeft(app: UserPackage) {
        if (!env.settings.isForceStopOnLeave(app.packageName)) {
            return
        }
        if (frontPackagesByDisplay.values.any { app in it }) {
            return
        }
        val activityManager = activityManager() ?: run {
            env.log.info("force-stop: ActivityManager unavailable, package=${app.packageName}")
            return
        }
        if (isVisible(activityManager, app)) {
            env.log.verbose("force-stop: ${app.packageName} user=${app.userId} still visible, skipped")
            return
        }
        try {
            ActivityManager::class.java
                .getMethod("forceStopPackageAsUser", String::class.java, Int::class.javaPrimitiveType)
                .invoke(activityManager, app.packageName, app.userId)
            env.log.info("force-stopped ${app.packageName} user=${app.userId}")
        } catch (e: Throwable) {
            env.log.info("force-stop failed: ${app.packageName} user=${app.userId}: ${e.cause ?: e}")
        }
    }

    private fun isVisible(activityManager: ActivityManager, app: UserPackage): Boolean {
        return runningTasks(activityManager).any { task ->
            val visible = Reflection.readBooleanField(task, "isVisibleRequested") ?: task.isVisible
            visible && app in FrontTask.packagesOf(task)
        }
    }

    private fun seedFrontTasks() {
        val activityManager = activityManager() ?: return
        for (task in runningTasks(activityManager)) {
            if (!task.isVisible) {
                continue
            }
            val frontTask = FrontTask.from(task) ?: continue
            if (frontTask.activityType in OVERLAY_ACTIVITY_TYPES) {
                continue
            }
            frontPackagesByDisplay.putIfAbsent(frontTask.displayId, frontTask.packages)
        }
        env.log.verbose("force-stop: front tasks $frontPackagesByDisplay")
    }

    private fun activityManager(): ActivityManager? {
        return env.systemContext.get()?.getSystemService(ActivityManager::class.java)
    }

    @Suppress("DEPRECATION")
    private fun runningTasks(activityManager: ActivityManager): List<ActivityManager.RunningTaskInfo> {
        return try {
            activityManager.getRunningTasks(Int.MAX_VALUE)
        } catch (e: Throwable) {
            env.log.info("getRunningTasks failed: ${e.message}")
            emptyList()
        }
    }

    private data class UserPackage(val packageName: String, val userId: Int)

    private class FrontTask(val displayId: Int, val activityType: Int, val packages: Set<UserPackage>) {
        companion object {
            fun from(task: TaskInfo): FrontTask? {
                val packages = packagesOf(task)
                if (packages.isEmpty()) {
                    return null
                }
                return FrontTask(
                    displayId = Reflection.readIntField(task, "displayId") ?: DEFAULT_DISPLAY,
                    activityType = Reflection.readIntField(task, "topActivityType") ?: ACTIVITY_TYPE_UNDEFINED,
                    packages = packages,
                )
            }

            fun packagesOf(task: TaskInfo): Set<UserPackage> {
                val userId = Reflection.readIntField(task, "userId") ?: return emptySet()
                return listOfNotNull(
                    task.baseActivity?.packageName,
                    task.topActivity?.packageName,
                    task.baseIntent?.component?.packageName,
                ).mapTo(HashSet()) { UserPackage(it, userId) }
            }
        }
    }

    companion object {
        private const val CONTROLLER_CLASS = "com.android.server.wm.TaskChangeNotificationController"
        private const val DEFAULT_DISPLAY = 0
        private const val ACTIVITY_TYPE_UNDEFINED = 0
        private const val ACTIVITY_TYPE_RECENTS = 3
        private const val ACTIVITY_TYPE_ASSISTANT = 4
        private const val ACTIVITY_TYPE_DREAM = 5
        private val OVERLAY_ACTIVITY_TYPES = setOf(
            ACTIVITY_TYPE_RECENTS,
            ACTIVITY_TYPE_ASSISTANT,
            ACTIVITY_TYPE_DREAM,
        )
    }
}

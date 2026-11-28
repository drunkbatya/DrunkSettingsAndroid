package com.drunkbatya.drunksettings.xposed

import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.HotReloadedParam
import io.github.libxposed.api.XposedModuleInterface.HotReloadingParam
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam

class DrunkSettingsModule : XposedModule() {
    private val log = ModuleLog(this)

    @Volatile
    private var runtime: ModuleRuntime? = null

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        log.info("module loaded: process=${param.processName} api=$apiVersion framework=$frameworkName $frameworkVersion")
    }

    override fun onSystemServerStarting(param: SystemServerStartingParam) {
        start(TargetProcess.SYSTEM_SERVER, param.classLoader)
    }

    override fun onPackageLoaded(param: PackageLoadedParam) {
        if (param.packageName != SYSTEM_UI_PACKAGE || !param.isFirstPackage) {
            return
        }
        start(TargetProcess.SYSTEM_UI, param.defaultClassLoader)
    }

    override fun onHotReloading(param: HotReloadingParam): Boolean {
        val current = runtime ?: return true
        current.release()
        runtime = null
        val savedState = HashMap<String, Any>()
        savedState[STATE_TARGET_PROCESS] = current.targetProcess.name
        savedState[STATE_CLASS_LOADER] = current.classLoader
        param.setSavedInstanceState(savedState)
        return true
    }

    override fun onHotReloaded(param: HotReloadedParam) {
        val savedState = param.savedInstanceState as? Map<*, *>
        val targetProcess = (savedState?.get(STATE_TARGET_PROCESS) as? String)
            ?.let { name -> TargetProcess.entries.firstOrNull { it.name == name } }
        val classLoader = savedState?.get(STATE_CLASS_LOADER) as? ClassLoader
        val replacedHookIds = if (targetProcess != null && classLoader != null) {
            start(targetProcess, classLoader).hookIds
        } else {
            emptySet()
        }
        var removed = 0
        for (handle in param.oldHookHandles) {
            if (handle.id !in replacedHookIds) {
                handle.unhook()
                removed += 1
            }
        }
        log.info("hot reloaded: process=${param.processName} replaced=${replacedHookIds.size} removed=$removed")
    }

    private fun start(targetProcess: TargetProcess, classLoader: ClassLoader): ModuleRuntime {
        val started = ModuleRuntime(this, targetProcess, classLoader, log)
        runtime = started
        started.start()
        return started
    }

    companion object {
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        private const val STATE_TARGET_PROCESS = "targetProcess"
        private const val STATE_CLASS_LOADER = "classLoader"
    }
}

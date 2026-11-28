package com.drunkbatya.drunksettings.xposed.hooks

import com.drunkbatya.drunksettings.xposed.ModuleLog
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

class HookInstaller(
    private val xposed: XposedInterface,
    private val log: ModuleLog,
) {
    private val installedHookIds = ConcurrentHashMap.newKeySet<String>()

    val hookIds: Set<String>
        get() = installedHookIds

    fun findClass(name: String, classLoader: ClassLoader): Class<*>? {
        val targetClass = runCatching { Class.forName(name, false, classLoader) }.getOrNull()
        if (targetClass == null) {
            log.info("class not found: $name")
        }
        return targetClass
    }

    fun hookAll(targetClass: Class<*>, methodName: String, hooker: XposedInterface.Hooker): Int {
        val methods = LinkedHashSet<Method>()
        methods.addAll(targetClass.declaredMethods)
        methods.addAll(targetClass.methods)
        var hooked = 0
        for (method in methods) {
            if (method.name != methodName) {
                continue
            }
            val hookId = method.toString()
            try {
                xposed.hook(method).setId(hookId).intercept(hooker)
                installedHookIds.add(hookId)
                hooked += 1
            } catch (e: Throwable) {
                log.info("hook failed: $hookId: ${e.javaClass.name}: ${e.message}")
            }
        }
        if (hooked == 0) {
            log.info("method not found: ${targetClass.name}.$methodName")
        } else {
            log.info("hooked $hooked method(s): ${targetClass.name}.$methodName")
        }
        return hooked
    }
}

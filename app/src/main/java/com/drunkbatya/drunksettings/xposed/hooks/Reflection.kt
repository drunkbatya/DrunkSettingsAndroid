package com.drunkbatya.drunksettings.xposed.hooks

import android.content.Context
import java.lang.reflect.Field

object Reflection {
    fun findField(instance: Any, fieldName: String): Field? {
        var current: Class<*>? = instance.javaClass
        while (current != null) {
            val field = runCatching { current.getDeclaredField(fieldName) }.getOrNull()
            if (field != null) {
                return runCatching { field.apply { isAccessible = true } }.getOrNull()
            }
            current = current.superclass
        }
        return null
    }

    fun readField(instance: Any?, fieldName: String): Any? {
        if (instance == null) {
            return null
        }
        val field = findField(instance, fieldName) ?: return null
        return runCatching { field.get(instance) }.getOrNull()
    }

    fun readBooleanField(instance: Any?, fieldName: String): Boolean? {
        return readField(instance, fieldName) as? Boolean
    }

    fun readIntField(instance: Any?, fieldName: String): Int? {
        return readField(instance, fieldName) as? Int
    }

    fun writeBooleanField(instance: Any, fieldName: String, value: Boolean): Boolean {
        val field = findField(instance, fieldName) ?: return false
        return runCatching {
            field.setBoolean(instance, value)
            true
        }.getOrDefault(false)
    }

    fun readContextField(instance: Any?): Context? {
        return readField(instance, "mContext") as? Context
    }

    fun invokeNoArgs(instance: Any, methodName: String): Any? {
        return runCatching { instance.javaClass.getMethod(methodName).invoke(instance) }.getOrNull()
    }
}

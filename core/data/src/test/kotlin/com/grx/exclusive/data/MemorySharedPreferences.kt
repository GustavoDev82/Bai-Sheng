package com.grx.exclusive.data

import java.io.File
import java.io.FileWriter
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Implementação mínima de SharedPreferences para testes JVM.
 * Persiste em XML no disco para compatibilidade total com o ProfileRepository.
 */
class MemorySharedPreferences(private val file: File) : android.content.SharedPreferences {

    private val lock = ReentrantLock()
    private val map = mutableMapOf<String, Any>()

    init {
        if (file.exists()) {
            // Carrega dados existentes se houver
            try {
                val content = file.readText()
                // Parse simples: <string name="key" value="..." /> ou <int name="key" value="..." />
                Regex("""name="([^"]+)"\s+value="([^"]+)""").findAll(content).forEach { match ->
                    val key = match.groupValues[1]
                    val value = match.groupValues[2]
                    map[key] = value.toIntOrNull() ?: value.toDoubleOrNull() ?: value.toBoolean() ?: value
                }
            } catch (_: Exception) {
                // Arquivo vazio ou corrompido — começa limpo
            }
        }
    }

    override fun getAll(): Map<String, *> = synchronized(map) { map.toMap() }
    override fun getString(key: String?, defValue: String?): String? = synchronized(map) { map[key] as? String ?: defValue }
    override fun getStringSet(key: String?, defValues: Set<String>?): Set<String>? = synchronized(map) { map[key] as? Set<String> ?: defValues }
    override fun getInt(key: String?, defValue: Int): Int = synchronized(map) { (map[key] as? Int) ?: defValue }
    override fun getLong(key: String?, defValue: Long): Long = synchronized(map) { (map[key] as? Long) ?: defValue }
    override fun getFloat(key: String?, defValue: Float): Float = synchronized(map) { (map[key] as? Float) ?: defValue }
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = synchronized(map) { (map[key] as? Boolean) ?: defValue }
    override fun contains(key: String?): Boolean = synchronized(map) { map.containsKey(key) }

    override fun edit(): SharedPreferences.Editor {
        return EditorImpl()
    }

    private fun save() {
        lock.withLock {
            val sb = StringBuilder().apply {
                append("<?xml version='1.0' encoding='UTF-8' standalone='true'?>\n")
                append("<map>\n")
                map.forEach { (key, value) ->
                    val type = when (value) {
                        is Int -> "int"
                        is Long -> "long"
                        is Float -> "float"
                        is Boolean -> "boolean"
                        else -> "string"
                    }
                    sb.append("  <${type} name=\"$key\" value=\"$value\" />\n")
                }
                append("</map>\n")
            }
            try {
                FileWriter(file).use { it.write(sb.toString()) }
            } catch (_: Exception) {
                // Ignora falhas de escrita em teste
            }
        }
    }

    private inner class EditorImpl : SharedPreferences.Editor {
        private val modifications = mutableMapOf<String, Any?>()
        private val removes = mutableSetOf<String>()

        override fun putString(key: String?, value: String?): EditorImpl {
            modifications[key] = value
            return this
        }

        override fun putStringSet(key: String?, values: Set<String>?): EditorImpl {
            modifications[key] = values
            return this
        }

        override fun putInt(key: String?, value: Int): EditorImpl {
            modifications[key] = value
            return this
        }

        override fun putLong(key: String?, value: Long): EditorImpl {
            modifications[key] = value
            return this
        }

        override fun putFloat(key: String?, value: Float): EditorImpl {
            modifications[key] = value
            return this
        }

        override fun putBoolean(key: String?, value: Boolean): EditorImpl {
            modifications[key] = value
            return this
        }

        override fun remove(key: String?): EditorImpl {
            removes.add(key)
            return this
        }

        override fun clear(): EditorImpl {
            removes.addAll(map.keys)
            return this
        }

        override fun apply() {
            lock.withLock {
                removes.forEach { map[it] = null }
                removes.clear()
                modifications.forEach { (k, v) ->
                    if (v == null) map.remove(k) else map[k] = v
                }
                modifications.clear()
                save()
            }
        }

        override fun commit(): Boolean {
            apply()
            return true
        }
    }
}

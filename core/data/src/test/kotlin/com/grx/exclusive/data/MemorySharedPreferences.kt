package com.grx.exclusive.data

import android.content.SharedPreferences

/**
 * Implementação mínima, em memória, de SharedPreferences para testes JVM.
 */
class MemorySharedPreferences : SharedPreferences {

    private val map = java.util.concurrent.ConcurrentHashMap<String, Any>()

    override fun getAll(): Map<String, *> = map.toMap()
    override fun getString(key: String?, defValue: String?): String? =
        map[key] as? String ?: defValue

    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        @Suppress("UNCHECKED_CAST")
        (map[key] as? Set<String>)?.toMutableSet() ?: defValues

    override fun getInt(key: String?, defValue: Int): Int =
        map[key] as? Int ?: defValue

    override fun getLong(key: String?, defValue: Long): Long =
        map[key] as? Long ?: defValue

    override fun getFloat(key: String?, defValue: Float): Float =
        map[key] as? Float ?: defValue

    override fun getBoolean(key: String?, defValue: Boolean): Boolean =
        map[key] as? Boolean ?: defValue

    override fun contains(key: String?): Boolean = map.containsKey(key)

    override fun edit(): SharedPreferences.Editor = EditorImpl()

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    private inner class EditorImpl : SharedPreferences.Editor {

        private val pending = LinkedHashMap<String?, Any?>()
        private var clearAll = false

        override fun putString(key: String?, value: String?): EditorImpl {
            pending[key] = value
            return this
        }

        override fun putStringSet(key: String?, values: MutableSet<String>?): EditorImpl {
            pending[key] = values
            return this
        }

        override fun putInt(key: String?, value: Int): EditorImpl {
            pending[key] = value
            return this
        }

        override fun putLong(key: String?, value: Long): EditorImpl {
            pending[key] = value
            return this
        }

        override fun putFloat(key: String?, value: Float): EditorImpl {
            pending[key] = value
            return this
        }

        override fun putBoolean(key: String?, value: Boolean): EditorImpl {
            pending[key] = value
            return this
        }

        override fun remove(key: String?): EditorImpl {
            pending[key] = null
            return this
        }

        override fun clear(): EditorImpl {
            clearAll = true
            return this
        }

        override fun apply() {
            commit()
        }

        override fun commit(): Boolean {
            synchronized(map) {
                if (clearAll) map.clear()
                pending.forEach { (key, value) ->
                    if (key == null) return@forEach
                    if (value == null) map.remove(key) else map[key] = value
                }
            }
            return true
        }
    }
}

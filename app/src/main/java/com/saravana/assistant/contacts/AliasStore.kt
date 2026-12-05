package com.saravana.assistant.contacts

import android.content.Context
import android.content.SharedPreferences

interface AliasStore {
    fun getContactIds(alias: String): List<Long>
    fun setAlias(alias: String, contactIds: List<Long>)
    fun addAlias(alias: String, contactId: Long)
    fun removeAlias(alias: String, contactId: Long? = null)
    fun getAll(): Map<String, List<Long>>
}

class InMemoryAliasStore(
    initial: Map<String, List<Long>> = emptyMap()
) : AliasStore {
    private val map = LinkedHashMap<String, List<Long>>()

    init {
        initial.forEach { (alias, ids) ->
            val key = normalizeAlias(alias)
            if (key.isNotEmpty() && ids.isNotEmpty()) {
                map[key] = ids.distinct()
            }
        }
    }

    override fun getContactIds(alias: String): List<Long> {
        val key = normalizeAlias(alias)
        return if (key.isEmpty()) emptyList() else map[key].orEmpty()
    }

    override fun setAlias(alias: String, contactIds: List<Long>) {
        val key = normalizeAlias(alias)
        if (key.isEmpty()) return
        val distinct = contactIds.distinct()
        if (distinct.isEmpty()) {
            map.remove(key)
        } else {
            map[key] = distinct
        }
    }

    override fun addAlias(alias: String, contactId: Long) {
        val key = normalizeAlias(alias)
        if (key.isEmpty()) return
        val updated = (map[key].orEmpty() + contactId).distinct()
        map[key] = updated
    }

    override fun removeAlias(alias: String, contactId: Long?) {
        val key = normalizeAlias(alias)
        if (key.isEmpty()) return
        if (contactId == null) {
            map.remove(key)
        } else {
            val remaining = map[key].orEmpty().filterNot { it == contactId }
            if (remaining.isEmpty()) map.remove(key) else map[key] = remaining
        }
    }

    override fun getAll(): Map<String, List<Long>> = map.toMap()
}

class SharedPreferencesAliasStore(
    context: Context,
    prefsName: String = "assistant_aliases"
) : AliasStore {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    override fun getContactIds(alias: String): List<Long> {
        val key = normalizeAlias(alias)
        if (key.isEmpty()) return emptyList()
        return decodeIds(prefs.getString(key, null))
    }

    override fun setAlias(alias: String, contactIds: List<Long>) {
        val key = normalizeAlias(alias)
        if (key.isEmpty()) return
        val distinct = contactIds.distinct()
        prefs.edit().apply {
            if (distinct.isEmpty()) remove(key) else putString(key, distinct.joinToString(","))
        }.apply()
    }

    override fun addAlias(alias: String, contactId: Long) {
        val key = normalizeAlias(alias)
        if (key.isEmpty()) return
        val updated = (getContactIds(key) + contactId).distinct()
        prefs.edit().putString(key, updated.joinToString(",")).apply()
    }

    override fun removeAlias(alias: String, contactId: Long?) {
        val key = normalizeAlias(alias)
        if (key.isEmpty()) return
        if (contactId == null) {
            prefs.edit().remove(key).apply()
        } else {
            val remaining = getContactIds(key).filterNot { it == contactId }
            setAlias(key, remaining)
        }
    }

    override fun getAll(): Map<String, List<Long>> {
        return prefs.all.mapNotNull { (key, value) ->
            val ids = decodeIds(value as? String)
            if (ids.isEmpty()) null else key to ids
        }.toMap()
    }

    private fun decodeIds(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.trim().toLongOrNull() }.distinct()
    }
}

private fun normalizeAlias(alias: String): String = alias.trim().lowercase()

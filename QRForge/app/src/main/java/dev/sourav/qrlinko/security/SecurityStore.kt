package dev.sourav.qrlinko.security

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Entry(val time: Long, val kind: Kind, val risk: Risk, val destination: String) {
    fun encode() = "$time|$kind|$risk|$destination"
}

data class Settings(val rules: Rules, val history: List<Entry>)

/** All reads and read-modify-write operations run on IO, serialized across activity instances. */
class SecurityStore(context: Context) {
    private val app = context.applicationContext
    private val prefs by lazy { app.getSharedPreferences("security", Context.MODE_PRIVATE) }
    private val threats by lazy {
        app.assets.open("threats.txt").bufferedReader().useLines { rows ->
            rows.filterNot { it.startsWith('#') }.mapNotNull(::normalizeDomain).toSet()
        }
    }

    private fun read(): Settings {
        val rules = Rules(
            blocked = prefs.getStringSet("blocked",null).orEmpty().toSet(),
            trusted = prefs.getStringSet("trusted",null).orEmpty().toSet(),
            threats = threats
        )
        val entries = prefs.getStringSet("history",null).orEmpty().map {
            val parts = it.split('|')
            Entry(parts[0].toLong(),Kind.valueOf(parts[1]),Risk.valueOf(parts[2]),parts[3])
        }.sortedByDescending { it.time }
        return Settings(rules,entries)
    }

    private suspend fun <T> transaction(block: () -> T) = withContext(Dispatchers.IO) {
        synchronized(SecurityStore::class.java) { block() }
    }

    suspend fun load() = transaction { read() }

    private fun save(entries: List<Entry>) {
        prefs.edit().putStringSet("history", entries.take(100).map { it.encode() }.toSet()).apply()
    }

    suspend fun assess(text: String, record: Boolean) = transaction {
        val state = read()
        val result = SecurityEngine(state.rules).analyze(text)
        if (record) {
            val entry = Entry(System.currentTimeMillis(),result.kind,result.risk,result.domain?.base.orEmpty())
            save(listOf(entry) + state.history)
        }
        result
    }

    suspend fun delete(entry: Entry?) = transaction {
        save(if (entry == null) emptyList() else read().history - entry)
        read()
    }

    suspend fun change(host: String, block: Boolean, add: Boolean) = transaction {
        val key = if (block) "blocked" else "trusted"
        val current = prefs.getStringSet(key,null).orEmpty()
        prefs.edit().putStringSet(key, if (add) current + host else current - host).apply()
        read()
    }
}

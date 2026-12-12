package com.capyreader.desktop

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.jocmp.capy.AccountPreferences
import com.jocmp.capy.DatabaseProvider
import com.jocmp.capy.PreferenceStoreProvider
import com.jocmp.capy.db.Database
import com.jocmp.capy.preferences.Preference
import com.jocmp.capy.preferences.PreferenceStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.Properties

/**
 * Desktop counterpart of the Android database provider: one SQLite file per
 * account, opened through the SQLDelight JDBC driver.
 */
class DesktopDatabaseProvider(private val rootDir: File) : DatabaseProvider {
    private val drivers = mutableMapOf<String, SqlDriver>()

    override fun build(accountID: String): Database {
        val driver = drivers.getOrPut(accountID) {
            val directory = File(rootDir, "accounts/$accountID").apply { mkdirs() }
            val file = File(directory, "capy.db")
            val isNew = !file.exists()

            JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}").also { driver ->
                if (isNew) {
                    Database.Schema.create(driver)
                }
            }
        }

        return Database(driver)
    }

    override fun delete(accountID: String) {
        drivers.remove(accountID)?.close()
        File(rootDir, "accounts/$accountID").deleteRecursively()
    }
}

/**
 * A [PreferenceStore] backed by a plain Java properties file, mirroring the
 * SharedPreferences store used on Android.
 */
class FilePreferenceStore(private val file: File) : PreferenceStore {
    private val properties = Properties().apply {
        if (file.exists()) {
            file.reader(Charsets.UTF_8).use { load(it) }
        }
    }

    internal fun read(key: String): String? = properties.getProperty(key)

    internal fun has(key: String): Boolean = properties.containsKey(key)

    internal fun write(key: String, value: String) {
        properties.setProperty(key, value)
        flush()
    }

    internal fun remove(key: String) {
        properties.remove(key)
        flush()
    }

    private fun flush() {
        file.parentFile?.mkdirs()
        file.writer(Charsets.UTF_8).use { properties.store(it, null) }
    }

    override fun getString(key: String, defaultValue: String): Preference<String> =
        FilePreference(this, key, defaultValue, { "s:$it" }, { it.removePrefix("s:") })

    override fun getLong(key: String, defaultValue: Long): Preference<Long> =
        FilePreference(this, key, defaultValue, { "l:$it" }, { it.removePrefix("l:").toLong() })

    override fun getInt(key: String, defaultValue: Int): Preference<Int> =
        FilePreference(this, key, defaultValue, { "i:$it" }, { it.removePrefix("i:").toInt() })

    override fun getFloat(key: String, defaultValue: Float): Preference<Float> =
        FilePreference(this, key, defaultValue, { "f:$it" }, { it.removePrefix("f:").toFloat() })

    override fun getBoolean(key: String, defaultValue: Boolean): Preference<Boolean> =
        FilePreference(this, key, defaultValue, { "b:$it" }, { it.removePrefix("b:").toBoolean() })

    override fun getStringSet(key: String, defaultValue: Set<String>): Preference<Set<String>> =
        FilePreference(
            store = this,
            key = key,
            default = defaultValue,
            encode = { "ss:" + it.joinToString(SEPARATOR) },
            decode = { it.removePrefix("ss:").split(SEPARATOR).filter { part -> part.isNotEmpty() }.toSet() },
        )

    override fun <T> getObject(
        key: String,
        defaultValue: T,
        serializer: (T) -> String,
        deserializer: (String) -> T,
    ): Preference<T> = FilePreference(
        store = this,
        key = key,
        default = defaultValue,
        encode = { "o:" + serializer(it) },
        decode = { deserializer(it.removePrefix("o:")) },
    )

    override fun clearAll() {
        properties.clear()
        flush()
    }

    private companion object {
        const val SEPARATOR = "\u0001"
    }
}

private class FilePreference<T>(
    private val store: FilePreferenceStore,
    private val key: String,
    private val default: T,
    private val encode: (T) -> String,
    private val decode: (String) -> T,
) : Preference<T> {
    private val state = MutableStateFlow(get())

    override fun key(): String = key

    override fun get(): T = store.read(key)?.let { value ->
        runCatching { decode(value) }.getOrNull()
    } ?: default

    override fun set(value: T) {
        store.write(key, encode(value))
        state.value = value
    }

    override fun isSet(): Boolean = store.has(key)

    override fun delete() {
        store.remove(key)
        state.value = default
    }

    override fun defaultValue(): T = default

    override fun changes(): Flow<T> = state

    override fun stateIn(scope: CoroutineScope): StateFlow<T> = state
}

class FilePreferenceStoreProvider(private val rootDir: File) : PreferenceStoreProvider {
    private val stores = mutableMapOf<String, FilePreferenceStore>()

    override fun build(accountID: String): AccountPreferences {
        val store = stores.getOrPut(accountID) {
            FilePreferenceStore(File(rootDir, "accounts/$accountID/preferences.properties"))
        }

        return AccountPreferences(store)
    }

    override fun delete(accountID: String) {
        stores.remove(accountID)
        File(rootDir, "accounts/$accountID/preferences.properties").delete()
    }
}

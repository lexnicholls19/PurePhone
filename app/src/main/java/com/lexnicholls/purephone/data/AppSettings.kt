package com.lexnicholls.purephone.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.lexnicholls.purephone.PhoneNumberNormalizer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import java.util.Locale

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class AppSettings(private val context: Context) {

    companion object {
        val IS_ACTIVE = booleanPreferencesKey("is_active")
        val SHOW_NOTIFICATIONS = booleanPreferencesKey("show_notifications")
        val MIGRATED_TO_ROOM = booleanPreferencesKey("migrated_to_room")
        val PAUSED_UNTIL_TIMESTAMP = longPreferencesKey("paused_until_timestamp")
        val ALLOW_REPEATED_CALLS = booleanPreferencesKey("allow_repeated_calls")
        val PAUSE_DURATION_MINUTES = intPreferencesKey("pause_duration_minutes")
    }

    val isActive: Flow<Boolean> = context.dataStore.data.map { it[IS_ACTIVE] ?: true }
    val showNotifications: Flow<Boolean> = context.dataStore.data.map { it[SHOW_NOTIFICATIONS] ?: true }
    val migratedToRoom: Flow<Boolean> = context.dataStore.data.map { it[MIGRATED_TO_ROOM] ?: false }
    val pausedUntilTimestamp: Flow<Long> = context.dataStore.data.map { it[PAUSED_UNTIL_TIMESTAMP] ?: 0L }
    val allowRepeatedCalls: Flow<Boolean> = context.dataStore.data.map { it[ALLOW_REPEATED_CALLS] ?: false }
    val pauseDurationMinutes: Flow<Int> = context.dataStore.data.map { it[PAUSE_DURATION_MINUTES] ?: 0 }

    suspend fun setIsActive(active: Boolean) {
        context.dataStore.edit { it[IS_ACTIVE] = active }
    }

    suspend fun setShowNotifications(show: Boolean) {
        context.dataStore.edit { it[SHOW_NOTIFICATIONS] = show }
    }

    suspend fun setPausedUntilTimestamp(timestamp: Long) {
        context.dataStore.edit { it[PAUSED_UNTIL_TIMESTAMP] = timestamp }
    }

    suspend fun setAllowRepeatedCalls(allow: Boolean) {
        context.dataStore.edit { it[ALLOW_REPEATED_CALLS] = allow }
    }

    suspend fun setPauseDurationMinutes(minutes: Int) {
        context.dataStore.edit { it[PAUSE_DURATION_MINUTES] = minutes }
    }

    suspend fun migrateToRoom(database: PurePhoneDatabase) {
        try {
            val prefs = context.dataStore.data.first()
            val isMigrated = prefs[MIGRATED_TO_ROOM] ?: false
            if (isMigrated) return

            val keysToRemove = mutableListOf<Preferences.Key<*>>()

            for ((key, value) in prefs.asMap()) {
                val keyName = key.name.lowercase(Locale.ROOT)
                if (keyName == IS_ACTIVE.name || keyName == SHOW_NOTIFICATIONS.name || keyName == MIGRATED_TO_ROOM.name ||
                    keyName == PAUSED_UNTIL_TIMESTAMP.name || keyName == ALLOW_REPEATED_CALLS.name ||
                    keyName == PAUSE_DURATION_MINUTES.name) {
                    continue
                }

                keysToRemove.add(key)

                if (keyName.contains("blocked")) {
                    when (value) {
                        is Set<*> -> {
                            value.forEach { item ->
                                val itemStr = item?.toString() ?: ""
                                if (itemStr.isNotBlank()) {
                                    parseAndInsertBlockedCall(itemStr, database)
                                }
                            }
                        }
                        is String -> {
                            if (value.isNotBlank()) {
                                parseAndInsertBlockedCall(value, database)
                            }
                        }
                    }
                } else if (keyName.contains("whitelist")) {
                    when (value) {
                        is Set<*> -> {
                            value.forEach { item ->
                                val itemStr = item?.toString() ?: ""
                                if (itemStr.isNotBlank()) {
                                    parseAndInsertWhitelist(itemStr, database)
                                }
                            }
                        }
                        is String -> {
                            if (value.isNotBlank()) {
                                parseAndInsertWhitelist(value, database)
                            }
                        }
                    }
                }
            }

            context.dataStore.edit { preferences ->
                keysToRemove.forEach { keyToRemove ->
                    preferences.remove(keyToRemove)
                }
                preferences[MIGRATED_TO_ROOM] = true
            }
        } catch (e: Exception) {
            e.printStackTrace()
            try {
                context.dataStore.edit { preferences ->
                    preferences[MIGRATED_TO_ROOM] = true
                }
            } catch (_: Exception) {}
        }
    }

    private fun parseAndInsertBlockedCall(dataStr: String, database: PurePhoneDatabase) {
        try {
            val trimmed = dataStr.trim()
            if (trimmed.startsWith("[")) {
                val array = JsonParser.parseString(trimmed).asJsonArray
                array.forEach { element ->
                    parseSingleBlockedElement(element, database)
                }
            } else if (trimmed.startsWith("{")) {
                val element = JsonParser.parseString(trimmed)
                parseSingleBlockedElement(element, database)
            } else {
                database.blockedCallDao().insert(
                    BlockedCallEntity(phoneNumber = trimmed, timestamp = System.currentTimeMillis())
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun parseSingleBlockedElement(element: JsonElement, database: PurePhoneDatabase) {
        if (element.isJsonObject) {
            val obj = element.asJsonObject
            val phone = obj.get("phoneNumber")?.asString ?: obj.get("number")?.asString
            val timestamp = obj.get("timestamp")?.asLong ?: System.currentTimeMillis()
            if (!phone.isNullOrBlank()) {
                database.blockedCallDao().insert(
                    BlockedCallEntity(phoneNumber = phone, timestamp = timestamp)
                )
            }
        } else if (element.isJsonPrimitive) {
            val phone = element.asString
            if (!phone.isNullOrBlank()) {
                database.blockedCallDao().insert(
                    BlockedCallEntity(phoneNumber = phone, timestamp = System.currentTimeMillis())
                )
            }
        }
    }

    private fun parseAndInsertWhitelist(dataStr: String, database: PurePhoneDatabase) {
        try {
            val trimmed = dataStr.trim()
            if (trimmed.startsWith("[")) {
                val array = JsonParser.parseString(trimmed).asJsonArray
                array.forEach { element ->
                    parseSingleWhitelistElement(element, database)
                }
            } else if (trimmed.startsWith("{")) {
                val element = JsonParser.parseString(trimmed)
                parseSingleWhitelistElement(element, database)
            } else {
                val normalized = PhoneNumberNormalizer.normalizeToE164(trimmed, context)
                database.whitelistDao().insert(
                    WhitelistEntity(
                        phoneNumber = trimmed,
                        normalizedNumber = normalized,
                        name = null,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun parseSingleWhitelistElement(element: JsonElement, database: PurePhoneDatabase) {
        if (element.isJsonObject) {
            val obj = element.asJsonObject
            val phone = obj.get("phoneNumber")?.asString ?: obj.get("number")?.asString
            val name = obj.get("name")?.asString
            val normalized = obj.get("normalizedNumber")?.asString
                ?: phone?.let { PhoneNumberNormalizer.normalizeToE164(it, context) } ?: ""
            val createdAt = obj.get("createdAt")?.asLong ?: System.currentTimeMillis()
            if (!phone.isNullOrBlank()) {
                database.whitelistDao().insert(
                    WhitelistEntity(
                        phoneNumber = phone,
                        normalizedNumber = normalized,
                        name = name,
                        createdAt = createdAt
                    )
                )
            }
        } else if (element.isJsonPrimitive) {
            val phone = element.asString
            if (!phone.isNullOrBlank()) {
                val normalized = PhoneNumberNormalizer.normalizeToE164(phone, context)
                database.whitelistDao().insert(
                    WhitelistEntity(
                        phoneNumber = phone,
                        normalizedNumber = normalized,
                        name = null,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }
}

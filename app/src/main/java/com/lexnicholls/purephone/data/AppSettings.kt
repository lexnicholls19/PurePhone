package com.lexnicholls.purephone.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class AppSettings(private val context: Context) {

    companion object {
        val IS_ACTIVE = booleanPreferencesKey("is_active")
        val SHOW_NOTIFICATIONS = booleanPreferencesKey("show_notifications")
    }

    val isActive: Flow<Boolean> = context.dataStore.data.map { it[IS_ACTIVE] ?: true }
    val showNotifications: Flow<Boolean> = context.dataStore.data.map { it[SHOW_NOTIFICATIONS] ?: true }

    suspend fun setIsActive(active: Boolean) {
        context.dataStore.edit { it[IS_ACTIVE] = active }
    }

    suspend fun setShowNotifications(show: Boolean) {
        context.dataStore.edit { it[SHOW_NOTIFICATIONS] = show }
    }
}

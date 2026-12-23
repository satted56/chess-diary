package com.chessdiary.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "user_prefs")

class UserPrefs(private val context: Context) {

    private object Keys {
        val USERNAME = stringPreferencesKey("chesscom_username")
        val LAST_SYNC_EPOCH = longPreferencesKey("last_sync_epoch")
        val LAST_SYNC_MESSAGE = stringPreferencesKey("last_sync_message")
    }

    val usernameFlow: Flow<String?> = context.dataStore.data.map { it[Keys.USERNAME] }
    val lastSyncEpochFlow: Flow<Long?> = context.dataStore.data.map { it[Keys.LAST_SYNC_EPOCH] }
    val lastSyncMessageFlow: Flow<String?> = context.dataStore.data.map { it[Keys.LAST_SYNC_MESSAGE] }

    suspend fun getUsername(): String? = usernameFlow.first()

    suspend fun setUsername(username: String) {
        context.dataStore.edit { it[Keys.USERNAME] = username }
    }

    suspend fun clearUsername() {
        context.dataStore.edit { it.remove(Keys.USERNAME) }
    }

    suspend fun setLastSync(epochSeconds: Long, message: String) {
        context.dataStore.edit {
            it[Keys.LAST_SYNC_EPOCH] = epochSeconds
            it[Keys.LAST_SYNC_MESSAGE] = message
        }
    }
}

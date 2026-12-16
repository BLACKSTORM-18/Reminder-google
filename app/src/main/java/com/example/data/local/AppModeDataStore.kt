package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AccountMode
import com.example.model.ThemeMode
import com.example.model.enumOrDefault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nudgeDataStore: DataStore<Preferences> by preferencesDataStore(name = "nudgeloop_mode")

class AppModeDataStore(private val context: Context) {
    private val keyAccountMode = stringPreferencesKey("account_mode")
    private val keyThemeMode = stringPreferencesKey("theme_mode")
    private val keyDynamicColor = booleanPreferencesKey("use_dynamic_color")
    private val keyPromptedLocalMerge = stringPreferencesKey("prompted_merge_uid")

    val accountMode: Flow<AccountMode> = context.nudgeDataStore.data.map { prefs ->
        enumOrDefault(prefs[keyAccountMode], AccountMode.UNSET)
    }

    val themeMode: Flow<ThemeMode> = context.nudgeDataStore.data.map { prefs ->
        enumOrDefault(prefs[keyThemeMode], ThemeMode.SYSTEM)
    }

    val useDynamicColor: Flow<Boolean> = context.nudgeDataStore.data.map { prefs ->
        prefs[keyDynamicColor] ?: false
    }

    val promptedMergeUid: Flow<String?> = context.nudgeDataStore.data.map { prefs ->
        prefs[keyPromptedLocalMerge]
    }

    suspend fun setAccountMode(mode: AccountMode) {
        context.nudgeDataStore.edit { it[keyAccountMode] = mode.name }
    }

    suspend fun setThemeSettings(themeMode: ThemeMode, useDynamicColor: Boolean) {
        context.nudgeDataStore.edit {
            it[keyThemeMode] = themeMode.name
            it[keyDynamicColor] = useDynamicColor
        }
    }

    suspend fun setPromptedMergeUid(uid: String?) {
        context.nudgeDataStore.edit {
            if (uid == null) it.remove(keyPromptedLocalMerge) else it[keyPromptedLocalMerge] = uid
        }
    }
}

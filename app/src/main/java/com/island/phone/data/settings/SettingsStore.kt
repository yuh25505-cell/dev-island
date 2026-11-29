package com.island.phone.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.island.phone.core.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal val Context.settingsDataStore by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val userNameKey = stringPreferencesKey("user_name")
    private val userAvatarKey = stringPreferencesKey("user_avatar")
    private val userEmailKey = stringPreferencesKey("user_email")
    private val pwdTimeKey = longPreferencesKey("pwd_request_time")
    private val pwdHashKey = stringPreferencesKey("pwd_request_hash")

    val themeMode: Flow<ThemeMode> = context.settingsDataStore.data.map { prefs ->
        ThemeMode.fromKey(prefs[themeKey])
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { prefs -> prefs[themeKey] = mode.key }
    }

    val userName: Flow<String> = context.settingsDataStore.data.map { prefs ->
        prefs[userNameKey].orEmpty()
    }

    val userAvatar: Flow<String> = context.settingsDataStore.data.map { prefs ->
        prefs[userAvatarKey].orEmpty()
    }

    // QQ 邮箱。现在只显示，等登录系统做好后由登录填入
    val userEmail: Flow<String> = context.settingsDataStore.data.map { prefs ->
        prefs[userEmailKey].orEmpty()
    }

    // 0 表示没有正在审核的改密码申请
    val passwordRequestTime: Flow<Long> = context.settingsDataStore.data.map { prefs ->
        prefs[pwdTimeKey] ?: 0L
    }

    suspend fun setUserName(name: String) {
        context.settingsDataStore.edit { prefs ->
            if (name.isBlank()) prefs.remove(userNameKey) else prefs[userNameKey] = name.trim()
        }
    }

    suspend fun setUserAvatar(source: String) {
        context.settingsDataStore.edit { prefs ->
            if (source.isBlank()) prefs.remove(userAvatarKey) else prefs[userAvatarKey] = source
        }
    }

    suspend fun setUserEmail(email: String) {
        context.settingsDataStore.edit { prefs ->
            if (email.isBlank()) prefs.remove(userEmailKey) else prefs[userEmailKey] = email.trim()
        }
    }

    // 只存新密码的加密结果，不存明文
    suspend fun submitPasswordRequest(passwordHash: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[pwdTimeKey] = System.currentTimeMillis()
            prefs[pwdHashKey] = passwordHash
        }
    }

    suspend fun cancelPasswordRequest() {
        context.settingsDataStore.edit { prefs ->
            prefs.remove(pwdTimeKey)
            prefs.remove(pwdHashKey)
        }
    }
}

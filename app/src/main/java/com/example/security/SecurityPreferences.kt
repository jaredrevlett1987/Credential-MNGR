package com.example.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vaultSecurityDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vaultscan_security_prefs"
)

data class VaultSecuritySettings(
    val pinLockEnabled: Boolean = false,
    val pinSalt: String = "",
    val pinHash: String = "",
    val biometricEnabled: Boolean = false,
    val screenShieldEnabled: Boolean = true,
    val autoClearClipboard: Boolean = true,
    val darkModeEnabled: Boolean = true
)

class SecurityPreferences(private val context: Context) {

    val settingsFlow: Flow<VaultSecuritySettings> = context.vaultSecurityDataStore.data.map { prefs ->
        VaultSecuritySettings(
            pinLockEnabled = prefs[KEY_PIN_LOCK_ENABLED] ?: false,
            pinSalt = prefs[KEY_PIN_SALT] ?: "",
            pinHash = prefs[KEY_PIN_HASH] ?: "",
            biometricEnabled = prefs[KEY_BIOMETRIC_ENABLED] ?: false,
            screenShieldEnabled = prefs[KEY_SCREEN_SHIELD] ?: true,
            autoClearClipboard = prefs[KEY_AUTO_CLEAR_CLIPBOARD] ?: true,
            darkModeEnabled = prefs[KEY_DARK_MODE] ?: true
        )
    }

    suspend fun saveMasterPin(salt: String, hash: String) {
        context.vaultSecurityDataStore.edit { prefs ->
            prefs[KEY_PIN_SALT] = salt
            prefs[KEY_PIN_HASH] = hash
            prefs[KEY_PIN_LOCK_ENABLED] = true
        }
    }

    suspend fun disableMasterPin() {
        context.vaultSecurityDataStore.edit { prefs ->
            prefs[KEY_PIN_LOCK_ENABLED] = false
            prefs[KEY_BIOMETRIC_ENABLED] = false
            prefs.remove(KEY_PIN_SALT)
            prefs.remove(KEY_PIN_HASH)
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.vaultSecurityDataStore.edit { prefs ->
            prefs[KEY_BIOMETRIC_ENABLED] = enabled
        }
    }

    suspend fun setScreenShieldEnabled(enabled: Boolean) {
        context.vaultSecurityDataStore.edit { prefs ->
            prefs[KEY_SCREEN_SHIELD] = enabled
        }
    }

    suspend fun setAutoClearClipboard(enabled: Boolean) {
        context.vaultSecurityDataStore.edit { prefs ->
            prefs[KEY_AUTO_CLEAR_CLIPBOARD] = enabled
        }
    }

    suspend fun setDarkModeEnabled(enabled: Boolean) {
        context.vaultSecurityDataStore.edit { prefs ->
            prefs[KEY_DARK_MODE] = enabled
        }
    }

    companion object {
        private val KEY_PIN_LOCK_ENABLED = booleanPreferencesKey("pin_lock_enabled")
        private val KEY_PIN_SALT = stringPreferencesKey("pin_salt")
        private val KEY_PIN_HASH = stringPreferencesKey("pin_hash")
        private val KEY_BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        private val KEY_SCREEN_SHIELD = booleanPreferencesKey("screen_shield_enabled")
        private val KEY_AUTO_CLEAR_CLIPBOARD = booleanPreferencesKey("auto_clear_clipboard")
        private val KEY_DARK_MODE = booleanPreferencesKey("dark_mode_enabled")
    }
}

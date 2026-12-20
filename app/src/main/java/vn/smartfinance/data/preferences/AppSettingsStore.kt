package vn.smartfinance.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import vn.smartfinance.core.session.ActiveSession
import vn.smartfinance.domain.model.DriveSyncSettings
import vn.smartfinance.domain.model.StorageMode
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Cài đặt lưu trữ/đồng bộ (không chứa token — token do Google Play services quản lý). */
@Singleton
class AppSettingsStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val session: ActiveSession,
) {

    val driveSettings: Flow<DriveSyncSettings> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs ->
            DriveSyncSettings(
                storageMode = prefs[STORAGE_MODE]?.let { runCatching { StorageMode.valueOf(it) }.getOrNull() }
                    ?: StorageMode.OFFLINE,
                folderPath = prefs[FOLDER_PATH] ?: session.defaultDriveFolder,
                accountEmail = prefs[ACCOUNT_EMAIL],
                lastSyncAt = prefs[LAST_SYNC_AT],
                signedOut = prefs[SIGNED_OUT] ?: false,
            )
        }

    suspend fun setStorageMode(mode: StorageMode) = dataStore.edit { it[STORAGE_MODE] = mode.name }

    suspend fun setFolderPath(path: String) = dataStore.edit { it[FOLDER_PATH] = path }

    suspend fun setAccount(email: String?) = dataStore.edit {
        if (email == null) it.remove(ACCOUNT_EMAIL) else it[ACCOUNT_EMAIL] = email
        it[SIGNED_OUT] = false
    }

    suspend fun setLastSyncAt(time: Long) = dataStore.edit { it[LAST_SYNC_AT] = time }

    suspend fun clearDrive() = dataStore.edit {
        it.remove(ACCOUNT_EMAIL)
        it.remove(LAST_SYNC_AT)
        it[STORAGE_MODE] = StorageMode.OFFLINE.name
        it[SIGNED_OUT] = true
    }

    private companion object {
        val STORAGE_MODE = stringPreferencesKey("storage_mode")
        val FOLDER_PATH = stringPreferencesKey("drive_folder_path")
        val ACCOUNT_EMAIL = stringPreferencesKey("drive_account_email")
        val LAST_SYNC_AT = longPreferencesKey("drive_last_sync_at")
        val SIGNED_OUT = booleanPreferencesKey("signed_out")
    }
}

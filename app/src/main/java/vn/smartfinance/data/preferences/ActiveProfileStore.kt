package vn.smartfinance.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Lưu id hồ sơ đang dùng; đọc lỗi IO thì coi như chưa chọn hồ sơ (không crash). */
@Singleton
class ActiveProfileStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val activeProfileId: Flow<Long?> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[KEY_ACTIVE_PROFILE] }

    suspend fun set(profileId: Long) {
        dataStore.edit { it[KEY_ACTIVE_PROFILE] = profileId }
    }

    suspend fun clear() {
        dataStore.edit { it.remove(KEY_ACTIVE_PROFILE) }
    }

    private companion object {
        val KEY_ACTIVE_PROFILE = longPreferencesKey("active_profile_id")
    }
}

package vn.smartfinance.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.repository.AppearanceRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppearanceStore @Inject constructor(private val dataStore: DataStore<Preferences>) : AppearanceRepository {

    private val prefs = dataStore.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    override fun observeDarkTheme(): Flow<Boolean> = prefs.map { it[DARK_THEME] ?: true }

    override suspend fun setDarkTheme(dark: Boolean): AppResult<Unit> = edit { it[DARK_THEME] = dark }

    override fun observeHomeWallet(profileId: Long): Flow<Long?> = prefs.map { it[homeWalletKey(profileId)] }

    override suspend fun setHomeWallet(profileId: Long, accountId: Long?): AppResult<Unit> = edit {
        val key = homeWalletKey(profileId)
        if (accountId == null) it.remove(key) else it[key] = accountId
    }

    private fun homeWalletKey(profileId: Long) = longPreferencesKey("home_wallet_$profileId")

    private suspend fun edit(block: (MutablePreferences) -> Unit): AppResult<Unit> = try {
        dataStore.edit(block)
        AppResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        AppResult.Failure(AppError.Storage(e))
    }

    private companion object {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
    }
}

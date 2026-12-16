package vn.smartfinance.data.ai

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.flatMap
import vn.smartfinance.core.security.SecureKeyStore
import vn.smartfinance.domain.ai.AiMode
import vn.smartfinance.domain.ai.AiProviderId
import vn.smartfinance.domain.ai.AiProviderSettings
import vn.smartfinance.domain.ai.AiSettings
import vn.smartfinance.domain.ai.AiSettingsRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cấu hình AI theo hồ sơ: chế độ, Base URL, model trong DataStore (không nhạy cảm);
 * API key mã hoá trong [SecureKeyStore], DataStore chỉ giữ cờ "đã có key" để giao diện quan sát được.
 */
@Singleton
class AiSettingsStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val secrets: SecureKeyStore,
) : AiSettingsRepository {

    override fun observe(profileId: Long): Flow<AiSettings> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs ->
            AiSettings(
                mode = prefs[modeKey(profileId)]?.let { runCatching { AiMode.valueOf(it) }.getOrNull() } ?: AiMode.AUTO,
                gemini = read(prefs, profileId, AiProviderId.GEMINI),
                claude = read(prefs, profileId, AiProviderId.CLAUDE),
            )
        }

    override suspend fun setMode(profileId: Long, mode: AiMode): AppResult<Unit> = edit { it[modeKey(profileId)] = mode.name }

    override suspend fun saveProvider(profileId: Long, provider: AiProviderId, settings: AiProviderSettings): AppResult<Unit> {
        val base = settings.baseUrl?.trim().orEmpty()
        if (base.isNotEmpty() && !base.startsWith("https://")) {
            return AppResult.Failure(AppError.Validation("Base URL phải bắt đầu bằng https://"))
        }
        return edit { prefs ->
            prefs.putOrRemove(key(profileId, provider, "base"), base)
            prefs.putOrRemove(key(profileId, provider, "fast"), settings.fastModel.trim())
            prefs.putOrRemove(key(profileId, provider, "smart"), settings.smartModel.trim())
        }
    }

    override suspend fun saveApiKey(profileId: Long, provider: AiProviderId, apiKey: String): AppResult<Unit> {
        val key = apiKey.trim()
        if (key.length < MIN_KEY_LENGTH || key.any(Char::isWhitespace)) {
            return AppResult.Failure(AppError.Validation("API Key không hợp lệ"))
        }
        return secrets.put(secretName(profileId, provider), key)
            .flatMap { edit { it[hasKeyKey(profileId, provider)] = true } }
    }

    override suspend fun clearApiKey(profileId: Long, provider: AiProviderId): AppResult<Unit> =
        secrets.remove(secretName(profileId, provider)).flatMap { edit { it.remove(hasKeyKey(profileId, provider)) } }

    override suspend fun apiKey(profileId: Long, provider: AiProviderId): String? =
        if (provider.requiresKey) secrets.get(secretName(profileId, provider)) else null

    private fun read(prefs: Preferences, profileId: Long, provider: AiProviderId): AiProviderSettings {
        val defaults = AiSettings.defaultsOf(provider) ?: AiSettings.DEFAULT_GEMINI
        return AiProviderSettings(
            baseUrl = prefs[key(profileId, provider, "base")],
            fastModel = prefs[key(profileId, provider, "fast")] ?: defaults.fastModel,
            smartModel = prefs[key(profileId, provider, "smart")] ?: defaults.smartModel,
            hasKey = prefs[hasKeyKey(profileId, provider)] == true,
        )
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit): AppResult<Unit> = try {
        dataStore.edit(block)
        AppResult.Success(Unit)
    } catch (e: IOException) {
        AppResult.Failure(AppError.Storage(e))
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.putOrRemove(key: Preferences.Key<String>, value: String) {
        if (value.isEmpty()) remove(key) else this[key] = value
    }

    private fun modeKey(profileId: Long) = stringPreferencesKey("ai_mode_$profileId")
    private fun key(profileId: Long, provider: AiProviderId, field: String) = stringPreferencesKey("ai_${provider.name}_${field}_$profileId")
    private fun hasKeyKey(profileId: Long, provider: AiProviderId) = booleanPreferencesKey("ai_${provider.name}_haskey_$profileId")
    private fun secretName(profileId: Long, provider: AiProviderId) = "ai_key_${provider.name}_$profileId"

    private companion object {
        const val MIN_KEY_LENGTH = 20
    }
}

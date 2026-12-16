package vn.smartfinance.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import vn.smartfinance.data.ai.AiSettingsStore
import vn.smartfinance.data.ai.providers.ClaudeAiProvider
import vn.smartfinance.data.ai.providers.GeminiAiProvider
import vn.smartfinance.data.ai.providers.LocalHeuristicAiProvider
import vn.smartfinance.domain.ai.AiProvider
import vn.smartfinance.domain.ai.AiSettingsRepository
import javax.inject.Singleton

/** Điểm mở rộng AI: thêm nhà cung cấp mới = thêm một dòng `@IntoSet` (ARCHITECTURE.md §5.2). */
@Module
@InstallIn(SingletonComponent::class)
abstract class AiModule {
    @Binds @Singleton abstract fun settings(impl: AiSettingsStore): AiSettingsRepository

    @Binds @IntoSet abstract fun local(impl: LocalHeuristicAiProvider): AiProvider
    @Binds @IntoSet abstract fun gemini(impl: GeminiAiProvider): AiProvider
    @Binds @IntoSet abstract fun claude(impl: ClaudeAiProvider): AiProvider
}

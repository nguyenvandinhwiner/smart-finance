package vn.smartfinance.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.ElementsIntoSet
import vn.smartfinance.data.bank.BankNotificationParser
import vn.smartfinance.data.bank.BankParserRegistry
import vn.smartfinance.data.bank.BuiltInBankRules
import vn.smartfinance.data.bank.RuleBasedParser
import vn.smartfinance.data.preferences.CaptureSettingsStore
import vn.smartfinance.domain.repository.BankRulesRepository
import vn.smartfinance.domain.repository.CaptureSettingsRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object BankParserModule {
    /** Parser có sẵn; module khác có thể đóng góp thêm parser viết tay bằng `@IntoSet`. */
    @Provides
    @ElementsIntoSet
    fun builtInParsers(): Set<BankNotificationParser> = BuiltInBankRules.ALL.map(::RuleBasedParser).toSet()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class CaptureBindings {
    @Binds @Singleton abstract fun captureSettings(impl: CaptureSettingsStore): CaptureSettingsRepository
    @Binds @Singleton abstract fun bankRules(impl: BankParserRegistry): BankRulesRepository
}

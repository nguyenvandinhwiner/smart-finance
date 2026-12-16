package vn.smartfinance.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import vn.smartfinance.data.backup.CloudSyncRepositoryImpl
import vn.smartfinance.data.backup.DatabaseBackupRepositoryImpl
import vn.smartfinance.data.excel.ExcelRepositoryImpl
import vn.smartfinance.data.local.AppDatabase
import vn.smartfinance.data.local.AppMigrations
import vn.smartfinance.data.repository.AccountRepositoryImpl
import vn.smartfinance.data.repository.AiConfigRepositoryImpl
import vn.smartfinance.data.repository.BudgetRepositoryImpl
import vn.smartfinance.data.repository.InvestmentRepositoryImpl
import vn.smartfinance.data.update.GitHubUpdateRepository
import vn.smartfinance.data.repository.CategoryRepositoryImpl
import vn.smartfinance.data.repository.FeatureConfigRepositoryImpl
import vn.smartfinance.data.repository.ProfileRepositoryImpl
import vn.smartfinance.data.repository.RecurringRepositoryImpl
import vn.smartfinance.data.repository.TransactionRepositoryImpl
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.AiConfigRepository
import vn.smartfinance.domain.repository.BudgetRepository
import vn.smartfinance.domain.repository.InvestmentRepository
import vn.smartfinance.domain.update.UpdateRepository
import vn.smartfinance.domain.repository.CategoryRepository
import vn.smartfinance.domain.repository.CloudSyncRepository
import vn.smartfinance.domain.repository.DatabaseBackupRepository
import vn.smartfinance.domain.repository.ExcelRepository
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.ProfileRepository
import vn.smartfinance.domain.repository.RecurringRepository
import vn.smartfinance.domain.repository.TransactionRepository
import javax.inject.Singleton

private val Context.appPreferences: DataStore<Preferences> by preferencesDataStore(name = "app_prefs")

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .addMigrations(*AppMigrations.ALL)
            .build()

    @Provides
    @Singleton
    fun providePreferences(@ApplicationContext context: Context): DataStore<Preferences> = context.appPreferences

    @Provides fun profileDao(db: AppDatabase) = db.profileDao()
    @Provides fun accountDao(db: AppDatabase) = db.accountDao()
    @Provides fun categoryDao(db: AppDatabase) = db.categoryDao()
    @Provides fun transactionDao(db: AppDatabase) = db.transactionDao()
    @Provides fun budgetDao(db: AppDatabase) = db.budgetDao()
    @Provides fun recurringDao(db: AppDatabase) = db.recurringDao()
    @Provides fun featureConfigDao(db: AppDatabase) = db.featureConfigDao()
    @Provides fun aiProviderConfigDao(db: AppDatabase) = db.aiProviderConfigDao()
    @Provides fun investmentDao(db: AppDatabase) = db.investmentDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds @Singleton abstract fun profile(impl: ProfileRepositoryImpl): ProfileRepository
    @Binds @Singleton abstract fun account(impl: AccountRepositoryImpl): AccountRepository
    @Binds @Singleton abstract fun category(impl: CategoryRepositoryImpl): CategoryRepository
    @Binds @Singleton abstract fun transaction(impl: TransactionRepositoryImpl): TransactionRepository
    @Binds @Singleton abstract fun budget(impl: BudgetRepositoryImpl): BudgetRepository
    @Binds @Singleton abstract fun recurring(impl: RecurringRepositoryImpl): RecurringRepository
    @Binds @Singleton abstract fun featureConfig(impl: FeatureConfigRepositoryImpl): FeatureConfigRepository
    @Binds @Singleton abstract fun aiConfig(impl: AiConfigRepositoryImpl): AiConfigRepository
    @Binds @Singleton abstract fun investment(impl: InvestmentRepositoryImpl): InvestmentRepository
    @Binds @Singleton abstract fun updates(impl: GitHubUpdateRepository): UpdateRepository
    @Binds @Singleton abstract fun excel(impl: ExcelRepositoryImpl): ExcelRepository
    @Binds @Singleton abstract fun databaseBackup(impl: DatabaseBackupRepositoryImpl): DatabaseBackupRepository
    @Binds @Singleton abstract fun cloudSync(impl: CloudSyncRepositoryImpl): CloudSyncRepository
}

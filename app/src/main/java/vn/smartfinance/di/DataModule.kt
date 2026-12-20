package vn.smartfinance.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import dagger.Binds
import vn.smartfinance.core.security.SecureKeyStore
import vn.smartfinance.core.session.ActiveSession
import vn.smartfinance.core.session.SessionStorage
import vn.smartfinance.data.auth.AuthRepositoryImpl
import vn.smartfinance.domain.auth.AuthRepository
import vn.smartfinance.data.security.AppLockRepositoryImpl
import vn.smartfinance.domain.security.AppLockRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import vn.smartfinance.data.backup.CloudSyncRepositoryImpl
import vn.smartfinance.data.backup.DatabaseBackupRepositoryImpl
import vn.smartfinance.data.excel.ExcelRepositoryImpl
import vn.smartfinance.data.local.AppDatabase
import vn.smartfinance.data.attachment.AttachmentRepositoryImpl
import vn.smartfinance.data.local.AppMigrations
import vn.smartfinance.data.repository.AccountRepositoryImpl
import vn.smartfinance.data.repository.AiConfigRepositoryImpl
import vn.smartfinance.data.repository.BudgetRepositoryImpl
import vn.smartfinance.data.repository.InvestmentRepositoryImpl
import vn.smartfinance.data.repository.InvestmentSnapshotRepositoryImpl
import vn.smartfinance.data.market.MarketPriceRepositoryImpl
import vn.smartfinance.data.preferences.AppearanceStore
import vn.smartfinance.data.update.GitHubUpdateRepository
import vn.smartfinance.data.repository.CategoryRepositoryImpl
import vn.smartfinance.data.repository.FeatureConfigRepositoryImpl
import vn.smartfinance.data.repository.ProfileRepositoryImpl
import vn.smartfinance.data.repository.RecurringRepositoryImpl
import vn.smartfinance.data.repository.TransactionRepositoryImpl
import vn.smartfinance.domain.repository.AccountRepository
import vn.smartfinance.domain.repository.AttachmentRepository
import vn.smartfinance.domain.repository.AiConfigRepository
import vn.smartfinance.domain.repository.BudgetRepository
import vn.smartfinance.domain.market.MarketPriceRepository
import vn.smartfinance.domain.repository.AppearanceRepository
import vn.smartfinance.domain.repository.InvestmentRepository
import vn.smartfinance.domain.repository.InvestmentSnapshotRepository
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

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    /** Phiên đăng nhập của tiến trình (D99): quyết định bộ tệp CSDL/cài đặt/khoá bên dưới. */
    @Provides
    @Singleton
    fun provideSession(@ApplicationContext context: Context): ActiveSession = SessionStorage.current(context)

    /** Chưa đăng nhập ⇒ CSDL tạm trong bộ nhớ: không đọc được dữ liệu của ai, ghi gì cũng mất khi tắt app. */
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context, session: ActiveSession): AppDatabase {
        val builder = session.storage.database
            ?.let { Room.databaseBuilder(context, AppDatabase::class.java, it) }
            ?: Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        return builder.addMigrations(*AppMigrations.ALL).build()
    }

    @Provides
    @Singleton
    fun providePreferences(@ApplicationContext context: Context, session: ActiveSession): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile(session.storage.preferences) })

    @Provides
    @Singleton
    fun provideSecureKeyStore(@ApplicationContext context: Context, session: ActiveSession): SecureKeyStore =
        SecureKeyStore(context, session.storage.secureStore)

    @Provides fun profileDao(db: AppDatabase) = db.profileDao()
    @Provides fun accountDao(db: AppDatabase) = db.accountDao()
    @Provides fun categoryDao(db: AppDatabase) = db.categoryDao()
    @Provides fun transactionDao(db: AppDatabase) = db.transactionDao()
    @Provides fun budgetDao(db: AppDatabase) = db.budgetDao()
    @Provides fun recurringDao(db: AppDatabase) = db.recurringDao()
    @Provides fun featureConfigDao(db: AppDatabase) = db.featureConfigDao()
    @Provides fun aiProviderConfigDao(db: AppDatabase) = db.aiProviderConfigDao()
    @Provides fun investmentDao(db: AppDatabase) = db.investmentDao()
    @Provides fun attachmentDao(db: AppDatabase) = db.attachmentDao()
    @Provides fun investmentSnapshotDao(db: AppDatabase) = db.investmentSnapshotDao()
    @Provides fun sheetSyncDao(db: AppDatabase) = db.sheetSyncDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds @Singleton abstract fun profile(impl: ProfileRepositoryImpl): ProfileRepository
    @Binds @Singleton abstract fun account(impl: AccountRepositoryImpl): AccountRepository
    @Binds @Singleton abstract fun attachment(impl: AttachmentRepositoryImpl): AttachmentRepository
    @Binds @Singleton abstract fun category(impl: CategoryRepositoryImpl): CategoryRepository
    @Binds @Singleton abstract fun transaction(impl: TransactionRepositoryImpl): TransactionRepository
    @Binds @Singleton abstract fun budget(impl: BudgetRepositoryImpl): BudgetRepository
    @Binds @Singleton abstract fun recurring(impl: RecurringRepositoryImpl): RecurringRepository
    @Binds @Singleton abstract fun featureConfig(impl: FeatureConfigRepositoryImpl): FeatureConfigRepository
    @Binds @Singleton abstract fun aiConfig(impl: AiConfigRepositoryImpl): AiConfigRepository
    @Binds @Singleton abstract fun investment(impl: InvestmentRepositoryImpl): InvestmentRepository
    @Binds @Singleton abstract fun investmentSnapshot(impl: InvestmentSnapshotRepositoryImpl): InvestmentSnapshotRepository
    @Binds @Singleton abstract fun updates(impl: GitHubUpdateRepository): UpdateRepository
    @Binds @Singleton abstract fun marketPrices(impl: MarketPriceRepositoryImpl): MarketPriceRepository
    @Binds @Singleton abstract fun appearance(impl: AppearanceStore): AppearanceRepository
    @Binds @Singleton abstract fun excel(impl: ExcelRepositoryImpl): ExcelRepository
    @Binds @Singleton abstract fun databaseBackup(impl: DatabaseBackupRepositoryImpl): DatabaseBackupRepository
    @Binds @Singleton abstract fun cloudSync(impl: CloudSyncRepositoryImpl): CloudSyncRepository
    @Binds @Singleton abstract fun appLock(impl: AppLockRepositoryImpl): AppLockRepository
    @Binds @Singleton abstract fun auth(impl: AuthRepositoryImpl): AuthRepository
}

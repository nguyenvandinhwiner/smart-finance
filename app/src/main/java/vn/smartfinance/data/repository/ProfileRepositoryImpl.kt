package vn.smartfinance.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.data.local.AppDatabase
import vn.smartfinance.data.local.dbCall
import vn.smartfinance.data.local.entity.AccountEntity
import vn.smartfinance.data.local.entity.ProfileEntity
import vn.smartfinance.data.local.toUnitResult
import vn.smartfinance.data.local.toDomain
import vn.smartfinance.data.preferences.ActiveProfileStore
import vn.smartfinance.data.seed.CategorySeeder
import vn.smartfinance.domain.model.AccountType
import vn.smartfinance.domain.model.CategorySet
import vn.smartfinance.domain.model.Profile
import vn.smartfinance.domain.model.ProfilePurpose
import vn.smartfinance.domain.repository.ProfileRepository
import javax.inject.Inject

class ProfileRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val activeProfile: ActiveProfileStore,
    private val seeder: CategorySeeder,
) : ProfileRepository {

    private val profileDao get() = db.profileDao()

    override fun observeProfiles(): Flow<List<Profile>> =
        profileDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeActiveProfileId(): Flow<Long?> = activeProfile.activeProfileId

    override suspend fun setActiveProfile(profileId: Long): AppResult<Unit> =
        dbCall { activeProfile.set(profileId) }

    override suspend fun createProfile(
        name: String,
        purpose: ProfilePurpose,
        categorySet: CategorySet,
    ): AppResult<Long> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return AppResult.Failure(AppError.Validation("Tên hồ sơ trống"))
        return dbCall {
            val template = seeder.loadTemplate(categorySet)
            db.withTransaction {
                val profileId = profileDao.insert(ProfileEntity(name = trimmed, currency = "VND", purpose = purpose, createdAt = now()))
                db.accountDao().insertAll(defaultAccounts(profileId))
                seeder.insert(profileId, template)
                profileId
            }
        }
    }

    override suspend fun renameProfile(profileId: Long, name: String): AppResult<Unit> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return AppResult.Failure(AppError.Validation("Tên hồ sơ trống"))
        return dbCall { profileDao.rename(profileId, trimmed) }.toUnitResult()
    }

    override suspend fun deleteProfile(profileId: Long): AppResult<Unit> {
        val count = dbCall { profileDao.count() }
        if (count is AppResult.Success && count.data <= 1) {
            return AppResult.Failure(AppError.Validation("Không thể xoá hồ sơ cuối cùng"))
        }
        val deleted = dbCall { profileDao.delete(profileId) }.toUnitResult()
        if (deleted is AppResult.Success && activeProfile.activeProfileId.first() == profileId) {
            dbCall { activeProfile.clear() }
        }
        return deleted
    }

    private fun defaultAccounts(profileId: Long) = listOf(
        "Tiền Mặt" to AccountType.WALLET,
        "Tiền Thẻ" to AccountType.WALLET,
        "Tiết Kiệm" to AccountType.SAVING,
        "Sổ Nợ" to AccountType.DEBT_BOOK,
    ).mapIndexed { index, (name, type) ->
        AccountEntity(
            profileId = profileId, name = name, type = type, initialBalance = 0, currency = "VND",
            interestRateBps = null, termMonths = null, maturityAt = null,
            color = null, icon = null, archived = false, sortOrder = index,
        )
    }

    private fun now() = System.currentTimeMillis()
}

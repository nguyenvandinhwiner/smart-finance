package vn.smartfinance.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.core.common.AppError
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.model.CategorySet
import vn.smartfinance.domain.model.DriveSyncSettings
import vn.smartfinance.domain.model.ImportReport
import vn.smartfinance.domain.model.Profile
import vn.smartfinance.domain.model.ProfilePurpose
import vn.smartfinance.domain.model.StorageMode
import vn.smartfinance.domain.model.SyncReport
import vn.smartfinance.domain.repository.CloudSyncRepository
import vn.smartfinance.domain.repository.ExcelRepository
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.ProfileRepository

class CompleteOnboardingUseCaseTest {
    private val profiles = FakeProfiles()
    private val features = FakeFeatures()
    private val excel = FakeExcel()
    private val cloud = FakeCloud()
    private val useCase = CompleteOnboardingUseCase(profiles, features, excel, cloud)

    private val base = OnboardingChoices("Gia đình", ProfilePurpose.FAMILY, CategorySet.BASIC, null, StorageMode.OFFLINE)

    @Test
    fun `tao ho so, chon lam ho so dang dung, che do offline`() = runTest {
        val result = (useCase(base) as AppResult.Success).data
        assertEquals(7L, result.profileId)
        assertNull(result.importReport)
        assertEquals(Triple("Gia đình", ProfilePurpose.FAMILY, CategorySet.BASIC), profiles.created)
        assertEquals(7L, profiles.active)
        assertEquals(StorageMode.OFFLINE, cloud.mode)
        assertTrue(features.enabled.isEmpty())
    }

    @Test
    fun `nhap Excel thi dung bo danh muc chi tiet roi nhap vao ho so moi`() = runTest {
        val result = (useCase(base.copy(importUri = "content://x")) as AppResult.Success).data
        assertEquals(CategorySet.DETAILED, profiles.created?.third)
        assertEquals(7L to "content://x", excel.imported)
        assertTrue(result.importReport is AppResult.Success)
    }

    @Test
    fun `chon Google Drive thi bat co DRIVE_SYNC`() = runTest {
        useCase(base.copy(storageMode = StorageMode.GOOGLE_DRIVE))
        assertEquals(StorageMode.GOOGLE_DRIVE, cloud.mode)
        assertEquals(mapOf(AppFeature.DRIVE_SYNC to true), features.enabled)
    }

    @Test
    fun `tao ho so loi thi dung lai`() = runTest {
        profiles.fail = true
        assertTrue(useCase(base.copy(importUri = "content://x")) is AppResult.Failure)
        assertNull(excel.imported)
        assertNull(profiles.active)
    }

    private class FakeProfiles : ProfileRepository {
        var created: Triple<String, ProfilePurpose, CategorySet>? = null
        var active: Long? = null
        var fail = false
        override fun observeProfiles(): Flow<List<Profile>> = emptyFlow()
        override fun observeActiveProfileId(): Flow<Long?> = emptyFlow()
        override suspend fun setActiveProfile(profileId: Long) = AppResult.Success(Unit).also { active = profileId }
        override suspend fun createProfile(name: String, purpose: ProfilePurpose, categorySet: CategorySet): AppResult<Long> {
            if (fail) return AppResult.Failure(AppError.Validation("lỗi"))
            created = Triple(name, purpose, categorySet)
            return AppResult.Success(7L)
        }
        override suspend fun renameProfile(profileId: Long, name: String) = AppResult.Success(Unit)
        override suspend fun deleteProfile(profileId: Long) = AppResult.Success(Unit)
    }

    private class FakeFeatures : FeatureConfigRepository {
        val enabled = mutableMapOf<AppFeature, Boolean>()
        override fun observeFeatures(profileId: Long): Flow<Map<AppFeature, Boolean>> = emptyFlow()
        override suspend fun setEnabled(profileId: Long, feature: AppFeature, enabled: Boolean) =
            AppResult.Success(Unit).also { this.enabled[feature] = enabled }
    }

    private class FakeExcel : ExcelRepository {
        var imported: Pair<Long, String>? = null
        override suspend fun importXlsx(profileId: Long, sourceUri: String): AppResult<ImportReport> {
            imported = profileId to sourceUri
            return AppResult.Success(ImportReport(1, 0, 0, emptyList(), emptyList(), emptyList()))
        }
        override suspend fun exportXlsx(profileId: Long, targetUri: String) = AppResult.Success(0)
    }

    private class FakeCloud : CloudSyncRepository {
        var mode: StorageMode? = null
        override fun observeSettings(): Flow<DriveSyncSettings> = emptyFlow()
        override suspend fun setStorageMode(mode: StorageMode) = AppResult.Success(Unit).also { this.mode = mode }
        override suspend fun setFolderPath(path: String) = AppResult.Success(Unit)
        override suspend fun connect(accountEmail: String?) = AppResult.Success(Unit)
        override suspend fun disconnect() = AppResult.Success(Unit)
        override suspend fun syncNow(profileId: Long): AppResult<SyncReport> = AppResult.Success(SyncReport(0, 0))
        override suspend fun importFromDrive(profileId: Long): AppResult<ImportReport> =
            AppResult.Failure(AppError.NotFound)
    }
}

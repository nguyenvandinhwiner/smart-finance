package vn.smartfinance.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.data.local.dao.AiProviderConfigDao
import vn.smartfinance.data.local.dao.BudgetDao
import vn.smartfinance.data.local.dao.FeatureConfigDao
import vn.smartfinance.data.local.dao.RecurringDao
import vn.smartfinance.data.local.dbCall
import vn.smartfinance.data.local.entity.AppFeatureConfigEntity
import vn.smartfinance.data.local.toDomain
import vn.smartfinance.data.local.toEntity
import vn.smartfinance.data.local.toUnitResult
import vn.smartfinance.domain.model.AiProviderConfig
import vn.smartfinance.domain.model.AppFeature
import vn.smartfinance.domain.model.Budget
import vn.smartfinance.domain.model.Recurring
import vn.smartfinance.domain.repository.AiConfigRepository
import vn.smartfinance.domain.repository.BudgetRepository
import vn.smartfinance.domain.repository.FeatureConfigRepository
import vn.smartfinance.domain.repository.RecurringRepository
import javax.inject.Inject

class BudgetRepositoryImpl @Inject constructor(private val dao: BudgetDao) : BudgetRepository {

    override fun observeBudgets(profileId: Long): Flow<List<Budget>> =
        dao.observeByProfile(profileId).map { list -> list.map { it.toDomain() } }

    override suspend fun save(budget: Budget): AppResult<Long> = dbCall {
        val entity = budget.toEntity()
        if (entity.id == 0L) dao.insert(entity) else entity.id.also { dao.update(entity) }
    }

    override suspend fun delete(profileId: Long, budgetId: Long): AppResult<Unit> =
        dbCall { dao.delete(profileId, budgetId) }.toUnitResult()
}

class RecurringRepositoryImpl @Inject constructor(private val dao: RecurringDao) : RecurringRepository {

    override fun observeRecurring(profileId: Long): Flow<List<Recurring>> =
        dao.observeByProfile(profileId).map { list -> list.map { it.toDomain() } }

    override suspend fun save(recurring: Recurring): AppResult<Long> = dbCall {
        val entity = recurring.toEntity()
        if (entity.id == 0L) dao.insert(entity) else entity.id.also { dao.update(entity) }
    }

    override suspend fun delete(profileId: Long, recurringId: Long): AppResult<Unit> =
        dbCall { dao.delete(profileId, recurringId) }.toUnitResult()
}

class FeatureConfigRepositoryImpl @Inject constructor(private val dao: FeatureConfigDao) : FeatureConfigRepository {

    override fun observeFeatures(profileId: Long): Flow<Map<AppFeature, Boolean>> =
        dao.observeByProfile(profileId).map { stored ->
            val overrides = stored.associate { it.feature to it.enabled }
            AppFeature.entries.associateWith { overrides[it] ?: it.defaultEnabled }
        }

    override suspend fun setEnabled(profileId: Long, feature: AppFeature, enabled: Boolean): AppResult<Unit> =
        dbCall { dao.upsert(AppFeatureConfigEntity(profileId, feature, enabled)) }
}

class AiConfigRepositoryImpl @Inject constructor(private val dao: AiProviderConfigDao) : AiConfigRepository {

    override fun observeConfigs(profileId: Long): Flow<List<AiProviderConfig>> =
        dao.observeByProfile(profileId).map { list -> list.map { it.toDomain() } }

    override suspend fun save(config: AiProviderConfig): AppResult<Unit> =
        dbCall { dao.upsert(config.toEntity()) }
}

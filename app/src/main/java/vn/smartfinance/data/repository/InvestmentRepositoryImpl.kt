package vn.smartfinance.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.flatMap
import vn.smartfinance.data.local.dao.InvestmentDao
import vn.smartfinance.data.local.dbCall
import vn.smartfinance.data.local.entity.InvestmentEntity
import vn.smartfinance.data.local.requireAffected
import vn.smartfinance.data.local.toUnitResult
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.domain.repository.InvestmentRepository
import javax.inject.Inject

class InvestmentRepositoryImpl @Inject constructor(private val dao: InvestmentDao) : InvestmentRepository {

    override fun observeInvestments(profileId: Long): Flow<List<Investment>> =
        dao.observeByProfile(profileId).map { list -> list.map { it.toDomain() } }

    override suspend fun save(investment: Investment): AppResult<Long> {
        val entity = investment.toEntity()
        if (entity.id == 0L) return dbCall { dao.insert(entity) }
        return dbCall { dao.update(entity) }.flatMap { rows -> rows.requireAffected() }.flatMap { AppResult.Success(entity.id) }
    }

    override suspend fun delete(profileId: Long, investmentId: Long): AppResult<Unit> =
        dbCall { dao.delete(profileId, investmentId) }.toUnitResult()

    private fun InvestmentEntity.toDomain() = Investment(
        id, profileId, assetClass, name, quantityMicros, unitPrice, costBasis, interestRateBps, startAt, termMonths, note, updatedAt,
    )

    private fun Investment.toEntity() = InvestmentEntity(
        id, profileId, assetClass, name, quantityMicros, unitPrice, costBasis, interestRateBps, startAt, termMonths, note, updatedAt,
    )
}

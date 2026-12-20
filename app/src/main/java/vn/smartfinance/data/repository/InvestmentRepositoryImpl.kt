package vn.smartfinance.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.core.common.flatMap
import vn.smartfinance.data.local.AppDatabase
import vn.smartfinance.data.local.dao.InvestmentDao
import vn.smartfinance.data.local.toEntity
import vn.smartfinance.data.local.dbCall
import vn.smartfinance.data.local.entity.InvestmentEntity
import vn.smartfinance.data.local.requireAffected
import vn.smartfinance.data.local.toUnitResult
import vn.smartfinance.domain.model.Investment
import vn.smartfinance.domain.repository.InvestmentRepository
import vn.smartfinance.domain.repository.InvestmentTrade
import javax.inject.Inject

class InvestmentRepositoryImpl @Inject constructor(
    private val dao: InvestmentDao,
    private val db: AppDatabase,
) : InvestmentRepository {

    override fun observeInvestments(profileId: Long): Flow<List<Investment>> =
        dao.observeByProfile(profileId).map { list -> list.map { it.toDomain() } }

    override suspend fun save(investment: Investment): AppResult<Long> {
        val entity = investment.toEntity()
        if (entity.id == 0L) return dbCall { dao.insert(entity) }
        return dbCall { dao.update(entity) }.flatMap { rows -> rows.requireAffected() }.flatMap { AppResult.Success(entity.id) }
    }

    override suspend fun delete(profileId: Long, investmentId: Long): AppResult<Unit> =
        dbCall { dao.delete(profileId, investmentId) }.toUnitResult()

    override suspend fun updatePrices(profileId: Long, prices: Map<Long, Long>, at: Long): AppResult<Unit> = dbCall {
        prices.forEach { (id, price) -> dao.updatePrice(profileId, id, price, at) }
    }

    override suspend fun applyTrade(profileId: Long, trade: InvestmentTrade): AppResult<Unit> = dbCall {
        db.withTransaction {
            trade.upserts.forEach { inv ->
                check(inv.profileId == profileId) { "profile mismatch" }
                val entity = inv.toEntity()
                if (entity.id == 0L) dao.insert(entity) else check(dao.update(entity) == 1) { "investment missing" }
            }
            trade.removeIds.forEach { id -> check(dao.delete(profileId, id) == 1) { "investment missing" } }
            trade.cash?.let { tx ->
                check(tx.profileId == profileId) { "profile mismatch" }
                val now = System.currentTimeMillis()
                db.transactionDao().insert(tx.copy(id = 0).toEntity(createdAt = now, updatedAt = now))
            }
        }
    }

    private fun InvestmentEntity.toDomain() = Investment(
        id, profileId, assetClass, name, quantityMicros, unitPrice, costBasis, interestRateBps, startAt, termMonths, note, updatedAt,
        symbol, priceAt,
    )

    private fun Investment.toEntity() = InvestmentEntity(
        id, profileId, assetClass, name, quantityMicros, unitPrice, costBasis, interestRateBps, startAt, termMonths, note, updatedAt,
        symbol, priceAt,
    )
}

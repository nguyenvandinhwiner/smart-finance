package vn.smartfinance.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.data.local.dao.InvestmentSnapshotDao
import vn.smartfinance.data.local.dbCall
import vn.smartfinance.data.local.entity.InvestmentSnapshotEntity
import vn.smartfinance.domain.repository.InvestmentSnapshotRepository
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InvestmentSnapshotRepositoryImpl @Inject constructor(private val dao: InvestmentSnapshotDao) : InvestmentSnapshotRepository {

    override fun observeMonthEndValues(profileId: Long): Flow<Map<YearMonth, Long>> =
        dao.observeByProfile(profileId).map { rows -> rows.associate { toYearMonth(it.month) to it.value } }

    override suspend fun record(profileId: Long, month: YearMonth, value: Long, costBasis: Long, at: Long): AppResult<Unit> = dbCall {
        dao.upsert(InvestmentSnapshotEntity(profileId, month.year * MONTHS_KEY + month.monthValue, value, costBasis, at))
    }

    private fun toYearMonth(key: Int): YearMonth = YearMonth.of(key / MONTHS_KEY, key % MONTHS_KEY)

    private companion object {
        const val MONTHS_KEY = 100
    }
}

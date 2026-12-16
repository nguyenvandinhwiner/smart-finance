package vn.smartfinance.domain.repository

import kotlinx.coroutines.flow.Flow
import vn.smartfinance.core.common.AppResult
import vn.smartfinance.domain.model.Investment

interface InvestmentRepository {
    fun observeInvestments(profileId: Long): Flow<List<Investment>>
    suspend fun save(investment: Investment): AppResult<Long>
    suspend fun delete(profileId: Long, investmentId: Long): AppResult<Unit>
}

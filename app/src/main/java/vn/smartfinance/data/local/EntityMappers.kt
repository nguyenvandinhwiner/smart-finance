package vn.smartfinance.data.local

import vn.smartfinance.data.local.entity.AccountEntity
import vn.smartfinance.data.local.entity.AiProviderConfigEntity
import vn.smartfinance.data.local.entity.BudgetEntity
import vn.smartfinance.data.local.entity.CategoryEntity
import vn.smartfinance.data.local.entity.ProfileEntity
import vn.smartfinance.data.local.entity.RecurringEntity
import vn.smartfinance.data.local.entity.TransactionEntity
import vn.smartfinance.domain.model.Account
import vn.smartfinance.domain.model.AiProviderConfig
import vn.smartfinance.domain.model.Budget
import vn.smartfinance.domain.model.Category
import vn.smartfinance.domain.model.Profile
import vn.smartfinance.domain.model.Recurring
import vn.smartfinance.domain.model.Transaction

internal fun ProfileEntity.toDomain() = Profile(id, name, currency, purpose, createdAt)

internal fun AccountEntity.toDomain() = Account(
    id, profileId, name, type, initialBalance, currency,
    interestRateBps, termMonths, maturityAt, color, icon, archived, sortOrder,
)

internal fun Account.toEntity() = AccountEntity(
    id, profileId, name.trim(), type, initialBalance, currency,
    interestRateBps, termMonths, maturityAt, color, icon, archived, sortOrder,
)

internal fun CategoryEntity.toDomain() =
    Category(id, profileId, parentId, name, kind, color, icon, hidden, sortOrder)

internal fun Category.toEntity() =
    CategoryEntity(id, profileId, parentId, name.trim(), kind, color, icon, hidden, sortOrder)

internal fun TransactionEntity.toDomain() = Transaction(
    id, profileId, timestamp, amount, currency, walletId, categoryId, excludeFromReport,
    event, note, linkedTransactionCode, transactionType, personName, status, source, dedupHash,
)

internal fun Transaction.toEntity(createdAt: Long, updatedAt: Long) = TransactionEntity(
    id, profileId, timestamp, amount, currency, walletId, categoryId, excludeFromReport,
    event, note, linkedTransactionCode, transactionType, personName?.trim(), status, source, dedupHash,
    createdAt, updatedAt,
)

internal fun BudgetEntity.toDomain() =
    Budget(id, profileId, categoryId, limitAmount, period, startAt, rollover)

internal fun Budget.toEntity() =
    BudgetEntity(id, profileId, categoryId, limitAmount, period, startAt, rollover)

internal fun RecurringEntity.toDomain() =
    Recurring(id, profileId, accountId, categoryId, amount, note, unit, interval, nextRunAt, endAt, active)

internal fun Recurring.toEntity() =
    RecurringEntity(id, profileId, accountId, categoryId, amount, note, unit, interval, nextRunAt, endAt, active)

internal fun AiProviderConfigEntity.toDomain() =
    AiProviderConfig(profileId, providerId, modelId, enabled, priority)

internal fun AiProviderConfig.toEntity() =
    AiProviderConfigEntity(profileId, providerId, modelId, enabled, priority)

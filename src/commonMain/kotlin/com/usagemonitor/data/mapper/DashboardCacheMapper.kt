package com.usagemonitor.data.mapper

import com.usagemonitor.data.dto.ApiUsageStatsCacheDto
import com.usagemonitor.data.dto.DashboardCacheDto
import com.usagemonitor.data.dto.ExtraCreditsCacheDto
import com.usagemonitor.data.dto.QuotaInfoCacheDto
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.ApiUsageNotice
import com.usagemonitor.domain.entity.ApiUsageStats
import com.usagemonitor.domain.entity.ExtraCreditsBalance
import com.usagemonitor.domain.entity.PeriodType
import com.usagemonitor.domain.entity.QuotaBlockReason
import com.usagemonitor.domain.entity.QuotaInfo
import com.usagemonitor.domain.entity.UsageAccountContext
import com.usagemonitor.domain.entity.UsageAccountKey
import com.usagemonitor.domain.entity.UsageTargetKey
import com.usagemonitor.domain.entity.UsageUnit
import com.usagemonitor.domain.entity.isObservedActivitySource
import kotlin.time.Instant

fun ApiUsageStats.toCacheDto(): ApiUsageStatsCacheDto {
    return ApiUsageStatsCacheDto(
        targetKey = targetKey.storageKey,
        source = source.name,
        apiName = apiName,
        quotas = quotas.map { quota -> quota.toCacheDto() },
        accountSource = accountContext?.key?.source?.name,
        accountProviderAccountId = accountContext?.key?.providerAccountId,
        accountWorkspaceId = accountContext?.key?.workspaceId,
        accountEmail = accountContext?.email,
        accountWorkspaceName = accountContext?.workspaceName,
        profileLabel = profileLabel,
        notices = notices.map { notice -> notice.name },
        planLabel = planLabel,
        fetchedAtEpochMillis = fetchedAt?.toEpochMilliseconds(),
        bankedResetCount = bankedResetCount,
        extraCredits = extraCredits?.toCacheDto()
    )
}

private fun ExtraCreditsBalance.toCacheDto(): ExtraCreditsCacheDto {
    return ExtraCreditsCacheDto(unlimited = unlimited, amount = amount)
}

private fun ExtraCreditsCacheDto.toDomain(): ExtraCreditsBalance {
    return ExtraCreditsBalance(unlimited = unlimited, amount = amount)
}

private fun QuotaInfo.toCacheDto(): QuotaInfoCacheDto {
    return QuotaInfoCacheDto(
        label = label,
        used = used,
        total = total,
        periodEndAtEpochMillis = periodEndAt.toEpochMilliseconds(),
        hasKnownResetAt = hasKnownResetAt,
        periodType = periodType.name,
        unit = unit.name,
        rawUsed = rawUsed,
        rawTotal = rawTotal,
        currencyCode = currencyCode,
        periodStartAtEpochMillis = periodStartAt?.toEpochMilliseconds(),
        blockReason = blockReason?.name
    )
}

fun DashboardCacheDto.toDomain(): List<ApiUsageStats> {
    return entries.mapNotNull { entry -> entry.toDomainOrNull(savedAtEpochMillis) }
}

private fun ApiUsageStatsCacheDto.toDomainOrNull(savedAtEpochMillis: Long): ApiUsageStats? {
    val parsedTargetKey = UsageTargetKey.fromStorageKey(targetKey) ?: return null
    val parsedSource = runCatching { ApiSource.valueOf(source) }.getOrNull() ?: return null
    val parsedQuotas = quotas.mapNotNull { quota -> quota.toDomainOrNull() }
    if (parsedQuotas.isEmpty() && !parsedSource.isObservedActivitySource()) {
        return null
    }

    val storedAccountSource = accountSource?.let { value -> runCatching { ApiSource.valueOf(value) }.getOrNull() }
    val parsedAccountContext = accountEmail?.let { email ->
        val providerAccountId = accountProviderAccountId ?: return@let null
        val accountKeySource = storedAccountSource ?: parsedSource
        runCatching {
            UsageAccountContext(
                key = UsageAccountKey(
                    source = accountKeySource,
                    providerAccountId = providerAccountId,
                    workspaceId = accountWorkspaceId
                ),
                email = email,
                workspaceName = accountWorkspaceName
            )
        }.getOrNull()
    }

    return runCatching {
        ApiUsageStats(
            source = parsedSource,
            targetKey = parsedTargetKey,
            apiName = apiName,
            quotas = parsedQuotas,
            accountContext = parsedAccountContext,
            profileLabel = profileLabel,
            notices = notices.mapNotNull { name -> runCatching { ApiUsageNotice.valueOf(name) }.getOrNull() }.toSet(),
            planLabel = planLabel,
            fetchedAt = Instant.fromEpochMilliseconds(fetchedAtEpochMillis ?: savedAtEpochMillis),
            bankedResetCount = bankedResetCount,
            extraCredits = extraCredits?.toDomain()
        )
    }.getOrNull()
}

private fun QuotaInfoCacheDto.toDomainOrNull(): QuotaInfo? {
    val parsedPeriodType = runCatching { PeriodType.valueOf(periodType) }.getOrNull() ?: return null
    val parsedUnit = runCatching { UsageUnit.valueOf(unit) }.getOrNull() ?: return null
    return QuotaInfo(
        label = label,
        used = used,
        total = total,
        periodEndAt = Instant.fromEpochMilliseconds(periodEndAtEpochMillis),
        hasKnownResetAt = hasKnownResetAt,
        periodType = parsedPeriodType,
        unit = parsedUnit,
        rawUsed = rawUsed,
        rawTotal = rawTotal,
        currencyCode = currencyCode,
        periodStartAt = periodStartAtEpochMillis?.let(Instant::fromEpochMilliseconds),
        // Nome desconhecido vira nulo: a linha continua, só sem o motivo.
        blockReason = blockReason?.let { name -> runCatching { QuotaBlockReason.valueOf(name) }.getOrNull() }
    )
}

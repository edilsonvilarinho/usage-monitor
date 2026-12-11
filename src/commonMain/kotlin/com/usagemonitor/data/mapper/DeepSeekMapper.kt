package com.usagemonitor.data.mapper

import com.usagemonitor.data.dto.DeepSeekBalanceInfoDto
import com.usagemonitor.data.dto.DeepSeekBalanceResponse
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.ApiUsageStats
import com.usagemonitor.domain.entity.DeepSeekBalanceCurrency
import com.usagemonitor.domain.entity.DeepSeekQuotaLabels
import com.usagemonitor.domain.entity.PeriodType
import com.usagemonitor.domain.entity.QuotaInfo
import com.usagemonitor.domain.entity.UsageUnit
import kotlin.time.Instant

object DeepSeekMapper {

    fun toUsageStats(
        response: DeepSeekBalanceResponse,
        currency: DeepSeekBalanceCurrency = DeepSeekBalanceCurrency.AUTOMATIC
    ): ApiUsageStats {
        if (!response.isAvailable) {
            throw IllegalStateException("DeepSeek API: conta indisponível")
        }

        val balanceInfo = selectBalanceInfo(response.balanceInfos, currency)

        val toppedUpCents = parseToCents(balanceInfo.toppedUpBalance)
        val grantedCents = parseToCents(balanceInfo.grantedBalance)

        // A moeda é a do item escolhido acima, e vale para as duas cotas: os dois
        // saldos saem da mesma entrada de `balance_infos`. Sem propagá-la, o
        // default "USD" de QuotaInfo prevalecia e uma conta em yuan aparecia com
        // cifrão de dólar — erro de fator ~7 sem sinalização nenhuma (issue #195).
        // Isto também tira o silêncio da escolha "USD ou o primeiro": ela continua
        // decidindo qual saldo exibir, mas agora a tela diz qual.
        val balanceCurrency = balanceInfo.currency

        val quotas = buildList {
            add(
                QuotaInfo(
                    label = DeepSeekQuotaLabels.BALANCE,
                    used = 0L,
                    total = toppedUpCents,
                    rawUsed = toppedUpCents,
                    rawTotal = toppedUpCents,
                    periodEndAt = Instant.DISTANT_FUTURE,
                    hasKnownResetAt = false,
                    periodType = PeriodType.INTERVAL,
                    unit = UsageUnit.CURRENCY_USD,
                    currencyCode = balanceCurrency
                )
            )
            if (grantedCents > 0L) {
                add(
                    QuotaInfo(
                        label = DeepSeekQuotaLabels.GRANTED,
                        used = 0L,
                        total = grantedCents,
                        rawUsed = grantedCents,
                        rawTotal = grantedCents,
                        periodEndAt = Instant.DISTANT_FUTURE,
                        hasKnownResetAt = false,
                        periodType = PeriodType.INTERVAL,
                        unit = UsageUnit.CURRENCY_USD,
                        currencyCode = balanceCurrency
                    )
                )
            }
        }

        return ApiUsageStats(
            source = ApiSource.DEEPSEEK,
            apiName = "DeepSeek",
            quotas = quotas
        )
    }

    // Escolhe a entrada de `balance_infos` que tem saldo (`total_balance` > 0), preferindo USD
    // entre as positivas. Sem nenhuma positiva, vale a regra antiga: USD, senão a primeira.
    // `total_balance` decide, não `topped_up_balance`: conta só com saldo concedido também tem
    // fundos. Issue #639: USD zerado com CNY com fundos saía com saldo 0.
    // Moeda fixa (USD ou CNY) vence: pega a entrada dessa moeda, mesmo com saldo zero. Sem ela, ou com
    // AUTOMATIC, vale a regra automática abaixo.
    private fun selectBalanceInfo(
        infos: List<DeepSeekBalanceInfoDto>,
        currency: DeepSeekBalanceCurrency
    ): DeepSeekBalanceInfoDto {
        val code = currency.isoCode
        val chosen = if (code == null) null else infos.firstOrNull { it.currency == code }
        if (chosen != null) return chosen
        val withBalance = infos.filter { (it.totalBalance.toDoubleOrNull() ?: 0.0) > 0.0 }
        return withBalance.firstOrNull { it.currency == "USD" }
            ?: withBalance.firstOrNull()
            ?: infos.firstOrNull { it.currency == "USD" }
            ?: infos.firstOrNull()
            ?: throw IllegalStateException("DeepSeek API: nenhuma informação de saldo disponível")
    }

    private fun parseToCents(value: String): Long {
        return ((value.toDoubleOrNull() ?: 0.0) * 100).toLong()
    }
}

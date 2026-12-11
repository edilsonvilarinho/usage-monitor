package com.usagemonitor.data

import com.usagemonitor.data.datasource.CodexSession
import com.usagemonitor.data.datasource.RemoteApiDataSource
import com.usagemonitor.data.dto.DeepSeekBalanceInfoDto
import com.usagemonitor.data.dto.DeepSeekBalanceResponse
import com.usagemonitor.data.repository.DeepSeekRepositoryImpl
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.DeepSeekBalanceCurrency
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DeepSeekRepositoryImplTest {

    private val successResponse = DeepSeekBalanceResponse(
        isAvailable = true,
        balanceInfos = listOf(
            DeepSeekBalanceInfoDto("USD", "10.00", "0.00", "10.00")
        )
    )

    private fun fakeDataSource(response: DeepSeekBalanceResponse): RemoteApiDataSource {
        return object : RemoteApiDataSource(io.ktor.client.HttpClient()) {
            override suspend fun fetchDeepSeekBalance(apiKey: String) = response
        }
    }

    @Test
    fun `returns success when api key present and response ok`() = kotlinx.coroutines.test.runTest {
        val repo = DeepSeekRepositoryImpl(
            apiDataSource = fakeDataSource(successResponse),
            apiKeyReader = { "test-key" }
        )

        val result = repo.getUsage()

        assertTrue(result.isSuccess)
        assertEquals(ApiSource.DEEPSEEK, result.getOrThrow().source)
    }

    // Issue #740: a preferência é lida a cada leitura, então uma troca vale na leitura seguinte.
    @Test
    fun `passes the currency preference to the mapper on every read`() = kotlinx.coroutines.test.runTest {
        val response = DeepSeekBalanceResponse(
            isAvailable = true,
            balanceInfos = listOf(
                DeepSeekBalanceInfoDto("USD", "5.00", "0.00", "5.00"),
                DeepSeekBalanceInfoDto("CNY", "120.00", "20.00", "100.00")
            )
        )
        var preference = DeepSeekBalanceCurrency.AUTOMATIC
        val repo = DeepSeekRepositoryImpl(
            apiDataSource = fakeDataSource(response),
            apiKeyReader = { "test-key" },
            currencyPreference = { preference }
        )

        val automatic = repo.getUsage().getOrThrow()
        preference = DeepSeekBalanceCurrency.CNY
        val cny = repo.getUsage().getOrThrow()

        assertEquals("USD", automatic.quotas[0].currencyCode)
        assertEquals(500L, automatic.quotas[0].total)
        assertEquals("CNY", cny.quotas[0].currencyCode)
        assertEquals(10000L, cny.quotas[0].total)
    }

    @Test
    fun `returns failure when api key missing`() = kotlinx.coroutines.test.runTest {
        val repo = DeepSeekRepositoryImpl(
            apiDataSource = fakeDataSource(successResponse),
            apiKeyReader = { null }
        )

        val result = repo.getUsage()

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("Chave da API DeepSeek não configurada"))
    }

    @Test
    fun `returns failure when datasource throws`() = kotlinx.coroutines.test.runTest {
        val datasource = object : RemoteApiDataSource(io.ktor.client.HttpClient()) {
            override suspend fun fetchDeepSeekBalance(apiKey: String): DeepSeekBalanceResponse {
                throw IllegalStateException("DeepSeek HTTP 401: Unauthorized")
            }
        }

        val repo = DeepSeekRepositoryImpl(
            apiDataSource = datasource,
            apiKeyReader = { "test-key" }
        )

        val result = repo.getUsage()

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("401"))
    }
}

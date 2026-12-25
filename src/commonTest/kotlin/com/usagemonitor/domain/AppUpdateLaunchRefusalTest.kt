package com.usagemonitor.domain

import com.usagemonitor.domain.entity.AppUpdateReceipt
import com.usagemonitor.domain.entity.AppUpdateReceiptStatus
import com.usagemonitor.domain.entity.NEW_VERSION_LAUNCH_REFUSED_REASON
import com.usagemonitor.domain.entity.SETUP_LAUNCH_REFUSED_REASON
import com.usagemonitor.domain.entity.isLaunchRefusedReceipt
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppUpdateLaunchRefusalTest {

    private fun receipt(
        status: AppUpdateReceiptStatus,
        reason: String?,
        version: String = "39.0.0"
    ): AppUpdateReceipt = AppUpdateReceipt(version = version, previousVersion = "38.0.1", status = status, reason = reason)

    @Test
    fun `setup refusal for the same version blocks the common exit`() {
        val failed = receipt(AppUpdateReceiptStatus.FAILED, SETUP_LAUNCH_REFUSED_REASON)

        assertTrue(isLaunchRefusedReceipt(failed, "39.0.0"))
    }

    @Test
    fun `new version refusal for the same version blocks the common exit`() {
        val failed = receipt(AppUpdateReceiptStatus.FAILED, NEW_VERSION_LAUNCH_REFUSED_REASON)

        assertTrue(isLaunchRefusedReceipt(failed, "39.0.0"))
    }

    @Test
    fun `other failure reasons never block`() {
        val failed = receipt(AppUpdateReceiptStatus.FAILED, "locked")

        assertFalse(isLaunchRefusedReceipt(failed, "39.0.0"))
    }

    @Test
    fun `refusal recorded for another version does not block`() {
        val failed = receipt(AppUpdateReceiptStatus.FAILED, SETUP_LAUNCH_REFUSED_REASON, version = "39.0.0")

        assertFalse(isLaunchRefusedReceipt(failed, "40.0.0"))
    }

    @Test
    fun `success or missing receipt never blocks`() {
        assertFalse(isLaunchRefusedReceipt(receipt(AppUpdateReceiptStatus.SUCCESS, null), "39.0.0"))
        assertFalse(isLaunchRefusedReceipt(null, "39.0.0"))
    }
}

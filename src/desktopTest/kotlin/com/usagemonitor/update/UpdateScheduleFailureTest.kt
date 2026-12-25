package com.usagemonitor.update

import com.usagemonitor.domain.entity.NEW_VERSION_LAUNCH_REFUSED_REASON
import com.usagemonitor.domain.entity.SETUP_LAUNCH_REFUSED_REASON
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

class UpdateScheduleFailureTest {

    @Test
    fun `setup refusal writes the receipt before relaunching the installed app`() {
        val events = mutableListOf<String>()

        handleUpdateScheduleFailure(
            version = "40.0.0",
            reason = SETUP_LAUNCH_REFUSED_REASON,
            writeReceipt = { version, reason -> events += "receipt:$version:$reason" },
            relaunch = { events += "relaunch" },
            onRelaunchFailure = { error -> events += "relaunch-failed:${error.message}" }
        )

        assertEquals(
            listOf("receipt:40.0.0:$SETUP_LAUNCH_REFUSED_REASON", "relaunch"),
            events
        )
    }

    @Test
    fun `another failure reason writes the receipt and does not relaunch`() {
        val events = mutableListOf<String>()

        handleUpdateScheduleFailure(
            version = "40.0.0",
            reason = NEW_VERSION_LAUNCH_REFUSED_REASON,
            writeReceipt = { version, reason -> events += "receipt:$version:$reason" },
            relaunch = { events += "relaunch" },
            onRelaunchFailure = { error -> events += "relaunch-failed:${error.message}" }
        )

        assertEquals(listOf("receipt:40.0.0:$NEW_VERSION_LAUNCH_REFUSED_REASON"), events)
    }

    @Test
    fun `a relaunch error is reported to the failure callback and does not escape`() {
        val events = mutableListOf<String>()

        handleUpdateScheduleFailure(
            version = "40.0.0",
            reason = SETUP_LAUNCH_REFUSED_REASON,
            writeReceipt = { version, reason -> events += "receipt:$version:$reason" },
            relaunch = { throw IOException("sem executável instalado") },
            onRelaunchFailure = { error -> events += "relaunch-failed:${error.message}" }
        )

        assertEquals(
            listOf("receipt:40.0.0:$SETUP_LAUNCH_REFUSED_REASON", "relaunch-failed:sem executável instalado"),
            events
        )
    }
}

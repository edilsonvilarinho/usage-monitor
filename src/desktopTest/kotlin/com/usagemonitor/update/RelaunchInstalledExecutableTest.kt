package com.usagemonitor.update

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class RelaunchInstalledExecutableTest {

    @Test
    fun `windows relaunches exactly the known installed command`() {
        val launches = mutableListOf<Pair<List<String>, File?>>()

        relaunchInstalledExecutable(
            osName = "Windows 11",
            currentCommand = { "C:\\Program Files\\Usage Monitor\\usage-monitor.exe" },
            launcher = { command, directory -> launches.add(command to directory) }
        )

        assertEquals(
            listOf<Pair<List<String>, File?>>(listOf("C:\\Program Files\\Usage Monitor\\usage-monitor.exe") to null),
            launches
        )
    }

    @Test
    fun `windows without a known command launches nothing`() {
        val launches = mutableListOf<Pair<List<String>, File?>>()

        relaunchInstalledExecutable(
            osName = "Windows 11",
            currentCommand = { null },
            launcher = { command, directory -> launches.add(command to directory) }
        )

        assertEquals(emptyList<Pair<List<String>, File?>>(), launches)
    }

    @Test
    fun `other systems launch nothing`() {
        val launches = mutableListOf<Pair<List<String>, File?>>()

        relaunchInstalledExecutable(
            osName = "Linux",
            currentCommand = { "/usr/bin/usage-monitor" },
            launcher = { command, directory -> launches.add(command to directory) }
        )

        assertEquals(emptyList<Pair<List<String>, File?>>(), launches)
    }
}

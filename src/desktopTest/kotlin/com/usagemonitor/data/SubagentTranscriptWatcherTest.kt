package com.usagemonitor.data

import com.usagemonitor.data.datasource.SubagentTranscriptWatcher
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class SubagentTranscriptWatcherTest {

    private val timeoutSeconds = 5L

    @Test
    fun `a new file under subagents fires onChange`() {
        val root = createTempDirectory("subagent-watch").toFile()
        try {
            val projects = File(root, "projects").apply { mkdirs() }
            File(projects, "proj/sess").mkdirs()
            val calls = CountDownLatch(1)
            val watcher = SubagentTranscriptWatcher(
                rootsProvider = { listOf(projects) },
                onChange = { calls.countDown() },
            )
            watcher.start()
            try {
                // A pasta subagents nasce depois do start: a sessão precisa ser observada para vê-la.
                File(projects, "proj/sess/subagents").mkdirs()
                File(projects, "proj/sess/subagents/agent-x.jsonl").writeText("{}\n")

                assertEquals(true, calls.await(timeoutSeconds, TimeUnit.SECONDS))
            } finally {
                watcher.close()
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `a burst of writes becomes one call`() {
        val root = createTempDirectory("subagent-watch").toFile()
        try {
            val subagents = File(root, "proj/sess/subagents").apply { mkdirs() }
            val count = AtomicInteger(0)
            val firstCall = CountDownLatch(1)
            val watcher = SubagentTranscriptWatcher(
                rootsProvider = { listOf(root) },
                onChange = {
                    count.incrementAndGet()
                    firstCall.countDown()
                },
                debounceMillis = 300L,
            )
            watcher.start()
            try {
                repeat(5) { index -> File(subagents, "agent-$index.jsonl").writeText("{}\n") }

                assertEquals(true, firstCall.await(timeoutSeconds, TimeUnit.SECONDS))
                // Folga além da janela de debounce: uma segunda chamada da mesma rajada apareceria aqui.
                Thread.sleep(1500)
                assertEquals(1, count.get())
            } finally {
                watcher.close()
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `close stops the events`() {
        val root = createTempDirectory("subagent-watch").toFile()
        try {
            val subagents = File(root, "proj/sess/subagents").apply { mkdirs() }
            val calls = CountDownLatch(1)
            val watcher = SubagentTranscriptWatcher(
                rootsProvider = { listOf(root) },
                onChange = { calls.countDown() },
                debounceMillis = 100L,
            )
            watcher.start()
            watcher.close()
            watcher.close()

            File(subagents, "agent-y.jsonl").writeText("{}\n")

            assertFalse(calls.await(1500, TimeUnit.MILLISECONDS))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `a missing root does not break start`() {
        val root = createTempDirectory("subagent-watch").toFile()
        try {
            val missing = File(root, "nao-existe")
            val watcher = SubagentTranscriptWatcher(
                rootsProvider = { listOf(missing) },
                onChange = {},
            )
            watcher.start()
            watcher.close()
        } finally {
            root.deleteRecursively()
        }
    }
}

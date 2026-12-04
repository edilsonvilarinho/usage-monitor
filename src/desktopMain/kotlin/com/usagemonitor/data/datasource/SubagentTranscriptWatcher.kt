package com.usagemonitor.data.datasource

import java.io.File
import java.io.IOException
import java.nio.file.ClosedWatchServiceException
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardWatchEventKinds.ENTRY_CREATE
import java.nio.file.StandardWatchEventKinds.ENTRY_DELETE
import java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY
import java.nio.file.StandardWatchEventKinds.OVERFLOW
import java.nio.file.WatchKey
import java.nio.file.WatchService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * Observa `projetos > sessão > subagents` e chama [onChange], com debounce, quando algo muda
 * em `subagents`. Só `java.nio`: no macOS o `WatchService` faz polling e o laço de 10/30 s cobre.
 */
class SubagentTranscriptWatcher(
    private val rootsProvider: () -> List<File>,
    private val onChange: () -> Unit,
    private val debounceMillis: Long = DEFAULT_DEBOUNCE_MILLIS,
) : AutoCloseable {

    private val closed = AtomicBoolean(false)

    @Volatile
    private var service: WatchService? = null

    // Profundidade de cada pasta observada. Escrita no start e depois só pela thread do laço.
    private val depthOf = HashMap<WatchKey, Int>()

    /** Registra as raízes e sobe a thread do laço. Falha ao registrar é relatada e não lança. */
    fun start() {
        if (closed.get() || service != null) return
        val watchService = try {
            FileSystems.getDefault().newWatchService()
        } catch (failure: IOException) {
            reportFailure("abrir o WatchService", failure)
            return
        }
        service = watchService
        rootsProvider().forEach { root -> observe(watchService, root.toPath(), ROOT_DEPTH) }
        val worker = Thread({ runLoop(watchService) }, "subagent-transcript-watcher")
        worker.isDaemon = true
        worker.start()
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        service?.close()
    }

    private fun runLoop(watchService: WatchService) {
        var dueAt = NO_PENDING
        while (!closed.get()) {
            val key = try {
                if (dueAt == NO_PENDING) {
                    watchService.take()
                } else {
                    watchService.poll(max(0L, dueAt - monotonicMillis()), TimeUnit.MILLISECONDS)
                }
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
                return
            } catch (closedService: ClosedWatchServiceException) {
                return
            }
            if (key != null && processKey(watchService, key) && dueAt == NO_PENDING) {
                dueAt = monotonicMillis() + debounceMillis
            }
            if (dueAt != NO_PENDING && monotonicMillis() >= dueAt) {
                dueAt = NO_PENDING
                fire()
            }
        }
    }

    private fun fire() {
        if (closed.get()) return
        try {
            onChange()
        } catch (failure: RuntimeException) {
            reportFailure("chamar onChange", failure)
        }
    }

    /** Trata os eventos de uma pasta e devolve true se algo em `subagents` mudou. */
    private fun processKey(watchService: WatchService, key: WatchKey): Boolean {
        val dir = key.watchable() as? Path
        val depth = depthOf[key]
        if (dir == null || depth == null) return false
        var touched = dir.fileName?.toString() == SUBAGENTS_DIR
        for (event in key.pollEvents()) {
            if (event.kind() == OVERFLOW) {
                touched = true
                continue
            }
            val name = event.context() as? Path ?: continue
            val child = dir.resolve(name)
            // Criação ou remoção da própria pasta `subagents`.
            if (depth == SESSION_DEPTH && name.toString() == SUBAGENTS_DIR) touched = true
            if (event.kind() == ENTRY_CREATE && isObservedChild(child, depth) &&
                observe(watchService, child, depth + 1)
            ) {
                touched = true
            }
        }
        if (!key.reset()) depthOf.remove(key)
        return touched
    }

    /** Registra [dir] e, recursivamente, as subpastas que o nível pede. Devolve true se achou `subagents`. */
    private fun observe(watchService: WatchService, dir: Path, depth: Int): Boolean {
        if (!Files.isDirectory(dir)) return false
        val key = try {
            dir.register(watchService, ENTRY_CREATE, ENTRY_DELETE, ENTRY_MODIFY)
        } catch (failure: IOException) {
            reportFailure("registrar pasta de nível $depth", failure)
            return false
        }
        depthOf[key] = depth
        if (depth == SUBAGENTS_DEPTH) return true
        var found = false
        for (child in childDirectories(dir, depth)) {
            if (observe(watchService, child, depth + 1)) found = true
        }
        return found
    }

    private fun childDirectories(dir: Path, depth: Int): List<Path> {
        return try {
            Files.newDirectoryStream(dir).use { stream -> stream.filter { child -> isObservedChild(child, depth) } }
        } catch (failure: IOException) {
            reportFailure("listar pasta de nível $depth", failure)
            emptyList()
        }
    }

    private fun isObservedChild(child: Path, parentDepth: Int): Boolean {
        if (parentDepth >= SUBAGENTS_DEPTH || !Files.isDirectory(child)) return false
        return parentDepth != SESSION_DEPTH || child.fileName?.toString() == SUBAGENTS_DIR
    }

    private fun reportFailure(action: String, failure: Exception) {
        System.err.println("SubagentTranscriptWatcher: falha ao $action: ${failure.javaClass.name}")
    }

    private companion object {
        const val DEFAULT_DEBOUNCE_MILLIS = 500L
        const val SUBAGENTS_DIR = "subagents"
        const val ROOT_DEPTH = 0
        const val SESSION_DEPTH = 2
        const val SUBAGENTS_DEPTH = 3
        const val NO_PENDING = Long.MAX_VALUE

        fun monotonicMillis(): Long = System.nanoTime() / 1_000_000L
    }
}

package com.usagemonitor.screenshots

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.usagemonitor.presentation.ui.theme.AppTheme
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicReference
import javax.imageio.ImageIO

/**
 * Gravador de quadros de uma cena Compose renderizada offscreen.
 *
 * Extraído do gerador do tour para servir também às demos da ajuda
 * (issue #184): os dois gravam a mesma coisa — quadros de composables reais com
 * dados sintéticos — em tamanhos diferentes. Duas cópias da mesma máquina de
 * relógio duplo divergiriam justamente no ponto que é difícil de acertar.
 *
 * Os dois relógios avançam juntos de propósito: os `delay` dos composables
 * esperam **tempo real** (rodam em `Dispatchers.Unconfined`), enquanto as
 * animações consomem o `nanoTime` passado a `render`. Avançar só um deixa a
 * cena em branco.
 */
internal class SceneRecorder(
    widthDp: Int,
    heightDp: Int,
    private val frameMillis: Long = FRAME_MILLIS,
    /** `false` guarda o quadro a 2×: é o que o tour em vídeo usa (#505). */
    private val downsample: Boolean = true,
    /** Densidade da cena; o vídeo grava a 4× porque a câmera dá zoom (#633), a ajuda fica em 2×. */
    private val scale: Int = SCALE,
    /** `true` não pinta o fundo da cena: o quadro sai com alfa, só os composables reais opacos (HUD sobre o céu do vídeo). */
    private val transparent: Boolean = false,
    /** `true` grava no ritmo do vídeo: 60 fps exatos, com o arredondamento acumulado (#717). */
    private val sixtyFps: Boolean = false,
    /** Pasta de gravação em fluxo; sem ela os quadros ficam em [frames]. */
    private val sequenceDir: File? = null
) {

    val frames = mutableListOf<GifFrame>()

    /** Quadros produzidos, retidos ou não: em fluxo [frames] fica vazio e a contagem continua valendo. */
    private var producedFrames = 0
    private var producedMillis = 0L

    /** Atraso de cada quadro produzido; [cutAfter] rebobina a soma a partir daqui. */
    private val delays = mutableListOf<Int>()

    /** Linhas de `frames.json` em fluxo, na ordem da gravação; a linha nasce no [enqueue], nunca na escrita. */
    private val manifest = mutableListOf<String>()

    /** Instante (ms da cena) em que começou cada pausa. */
    private val starts = mutableListOf<Long>()

    /** Escritores de PNG em fluxo: poucos, porque cada quadro a 4x ocupa dezenas de MB na memória. */
    private val writers: ExecutorService? =
        if (sequenceDir == null) null else Executors.newFixedThreadPool(WRITER_THREADS) { runnable -> daemonThread(runnable) }

    /** Fila limitada: cada escrita pendente guarda uma vaga, e [enqueue] espera quando não há mais. */
    private val queueSlots = Semaphore(WRITE_QUEUE_LIMIT)

    /** Primeira falha de escrita; [finish] a relança. */
    private val writeFailure = AtomicReference<Throwable?>(null)

    val holdStarts: List<Long> get() = starts

    val frameCount: Int get() = producedFrames

    val elapsedMillis: Long get() = producedMillis

    init {
        // Uma tomada nova apaga os quadros da anterior antes de gravar.
        if (sequenceDir != null) clearFrameSequence(sequenceDir)
    }

    /** Em fluxo espera as escritas, relança a primeira falha e grava `frames.json` e `steps.json`; em memória não faz nada. */
    fun finish() {
        if (sequenceDir == null) return
        awaitWrites()
        val failure = writeFailure.get()
        if (failure != null) throw failure
        File(sequenceDir, FRAMES_MANIFEST).writeText(manifest.joinToString(prefix = "[", postfix = "]", separator = ","))
        writeHoldSteps(sequenceDir, starts)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private val scene = ImageComposeScene(
        width = widthDp * scale,
        height = heightDp * scale,
        density = Density(scale.toFloat())
    )

    private var sceneNanos = 0L

    @OptIn(ExperimentalComposeUiApi::class)
    fun setContent(content: @Composable () -> Unit) {
        scene.setContent {
            AppTheme(isDark = true) {
                if (transparent) {
                    // Sem Surface não há fundo; a cor do texto padrão continua a do tema.
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        content()
                    }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        content()
                    }
                }
            }
        }
        scene.render(0L)
    }

    /** Grava [durationMillis] de movimento, com [onFrame] recebendo 0..1. */
    fun animate(durationMillis: Long, onFrame: (Float) -> Unit) {
        val count = framesFor(durationMillis).coerceAtLeast(1)
        for (index in 1..count) {
            onFrame(index.toFloat() / count)
            recordFrame()
        }
    }

    /**
     * Uma pausa. No GIF: [SETTLE_FRAMES] quadros normais e um quadro longo. No vídeo (60 fps) são só quadros
     * de até 17 ms; o `steps.json` marca onde a pausa começou.
     */
    fun hold(durationMillis: Long) {
        starts += producedMillis
        if (sixtyFps) {
            repeat(framesFor(durationMillis)) { recordFrame() }
            return
        }
        repeat(SETTLE_FRAMES) { recordFrame() }
        emit(step(frameMillis), durationMillis.toInt())
    }

    /**
     * Troca o que vem depois do quadro [index] por uma espera de [holdMillis]: o quadro fica com o seu atraso e, em
     * fluxo, a espera vira cópias do PNG dele a 60 fps. É o que segura o "Copiado" do vídeo (#717).
     */
    fun holdFrameAt(index: Int, holdMillis: Long) {
        require(index in 0 until producedFrames) { "Quadro $index fora da gravação de $producedFrames." }
        cutAfter(index)
        starts += producedMillis
        if (sequenceDir == null) {
            frames += GifFrame(frames[index].image, holdMillis.toInt())
            account(holdMillis.toInt())
            return
        }
        val source = File(sequenceDir, frameFileName(index))
        repeat(framesFor(holdMillis)) {
            enqueue(nextDelay()) { target -> Files.copy(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING) }
        }
    }

    /** Descarta os quadros depois de [index] e rebobina a contagem e o tempo até ele. */
    private fun cutAfter(index: Int) {
        if (sequenceDir == null) {
            while (frames.size > index + 1) frames.removeAt(frames.size - 1)
        } else {
            // Só depois de esperar as escritas: um PNG ainda em voo sairia do disco por baixo dela.
            awaitWrites()
            for (stale in index + 1 until producedFrames) File(sequenceDir, frameFileName(stale)).delete()
            while (manifest.size > index + 1) manifest.removeAt(manifest.size - 1)
        }
        while (delays.size > index + 1) delays.removeAt(delays.size - 1)
        producedFrames = index + 1
        producedMillis = delays.sumOf { delay -> delay.toLong() }
    }

    /** Leva o ponteiro a ([xDp], [yDp]) da cena, para hover que só o mouse abre. */
    @OptIn(ExperimentalComposeUiApi::class)
    fun moveMouse(xDp: Float, yDp: Float) {
        scene.sendPointerEvent(PointerEventType.Move, Offset(xDp * scale, yDp * scale))
    }

    /** Aperta e solta o botão em ([xDp], [yDp]): o clique real do composable sob o ponteiro. */
    @OptIn(ExperimentalComposeUiApi::class)
    fun clickMouse(xDp: Float, yDp: Float) {
        val position = Offset(xDp * scale, yDp * scale)
        scene.sendPointerEvent(PointerEventType.Press, position, buttons = PointerButtons(isPrimaryPressed = true))
        scene.sendPointerEvent(PointerEventType.Release, position)
    }

    /** Roda o scroll real do composable; cabeçalho e rodapé não são deslocados junto. */
    @OptIn(ExperimentalComposeUiApi::class)
    fun scrollMouse(xDp: Float, yDp: Float, verticalDelta: Float) {
        scene.sendPointerEvent(PointerEventType.Scroll, Offset(xDp * scale, yDp * scale),
            scrollDelta = Offset(0f, verticalDelta))
    }

    /**
     * Pressão longa e arrasto real: pressiona em [from], segura [holdMillis] (o tempo de espera do gesto é
     * real, e cada quadro dorme `frameMillis`), move em um passo por quadro até [to] em [moveMillis] e solta.
     * [onPointer] recebe cada posição (dp) para o ponteiro sintético acompanhar o gesto.
     */
    @OptIn(ExperimentalComposeUiApi::class)
    fun drag(from: Offset, to: Offset, holdMillis: Long, moveMillis: Long, onPointer: (Offset) -> Unit = {}) {
        val primary = PointerButtons(isPrimaryPressed = true)
        onPointer(from)
        scene.sendPointerEvent(PointerEventType.Move, from * scale.toFloat())
        scene.sendPointerEvent(PointerEventType.Press, from * scale.toFloat(), buttons = primary)
        // A pressão longa é só tempo: nenhum evento chega à cena enquanto ela dura.
        repeat(framesFor(holdMillis)) { recordFrame() }
        val count = framesFor(moveMillis).coerceAtLeast(1)
        for (index in 1..count) {
            val position = from + (to - from) * smoothStep(index.toFloat() / count)
            onPointer(position)
            scene.sendPointerEvent(PointerEventType.Move, position * scale.toFloat(), buttons = primary)
            recordFrame()
        }
        scene.sendPointerEvent(PointerEventType.Release, to * scale.toFloat())
        // Um quadro depois de soltar: a vaga nova começa a assentar.
        recordFrame()
    }

    @OptIn(ExperimentalComposeUiApi::class)
    fun close() {
        writers?.shutdown()
        scene.close()
    }

    /** Quantos quadros cobrem [durationMillis] no ritmo da gravação. */
    private fun framesFor(durationMillis: Long): Int =
        if (sixtyFps) ((durationMillis * 60L + 500L) / 1_000L).toInt() else (durationMillis / frameMillis).toInt()

    /** Um quadro adiante, com o atraso dele na cadência da gravação. */
    private fun recordFrame() {
        val delay = nextDelay()
        emit(step(delay.toLong()), delay)
    }

    /** 60 fps: a diferença entre os ms arredondados acumulados (17, 16, 17...); no GIF, [FRAME_MILLIS]. */
    private fun nextDelay(): Int {
        if (!sixtyFps) return frameMillis.toInt()
        return (cumulativeMillis(producedFrames + 1) - cumulativeMillis(producedFrames)).toInt()
    }

    /** Ms da cena no quadro [index] a 60 fps, arredondado meio para cima. */
    private fun cumulativeMillis(index: Int): Long = (index * 1_000L + 30L) / 60L

    /** Guarda o quadro na memória ou, em fluxo, manda o PNG para o pool de escrita. */
    private fun emit(image: BufferedImage, delayMillis: Int) {
        if (sequenceDir == null) {
            frames += GifFrame(image, delayMillis)
            account(delayMillis)
        } else {
            enqueue(delayMillis) { target -> ImageIO.write(image, "png", target) }
        }
    }

    /** Conta um quadro produzido, retido ou não. */
    private fun account(delayMillis: Int) {
        delays += delayMillis
        producedFrames++
        producedMillis += delayMillis
    }

    /**
     * Em fluxo: reserva uma vaga, dá nome e linha de manifesto ao quadro no momento do envio e entrega [write] ao pool.
     * A falha de uma escrita vai para [writeFailure] e a vaga volta mesmo assim, para a fila não travar.
     */
    private fun enqueue(delayMillis: Int, write: (File) -> Unit) {
        val pool = checkNotNull(writers) { "Escrita em fluxo sem pool." }
        val name = frameFileName(producedFrames)
        val target = File(checkNotNull(sequenceDir) { "Escrita em fluxo sem pasta." }, name)
        queueSlots.acquire()
        manifest += """{"file":"$name","delayMillis":$delayMillis}"""
        account(delayMillis)
        pool.execute {
            try {
                write(target)
            } catch (failure: Throwable) {
                writeFailure.compareAndSet(null, failure)
            } finally {
                queueSlots.release()
            }
        }
    }

    /** Espera todas as escritas pendentes: tomar todas as vagas só volta quando nenhuma escrita está em voo. */
    private fun awaitWrites() {
        queueSlots.acquire(WRITE_QUEUE_LIMIT)
        queueSlots.release(WRITE_QUEUE_LIMIT)
    }

    private fun daemonThread(runnable: Runnable): Thread {
        val thread = Thread(runnable)
        thread.isDaemon = true
        return thread
    }

    /** Avança [advanceMillis] no relógio da cena e renderiza. */
    @OptIn(ExperimentalComposeUiApi::class)
    private fun step(advanceMillis: Long): BufferedImage {
        Thread.sleep(advanceMillis)
        sceneNanos += advanceMillis * 1_000_000L
        // A mutação de estado veio de fora de qualquer snapshot; sem isto o
        // recompositor só a enxergaria no quadro seguinte, ou em nenhum.
        Snapshot.sendApplyNotifications()
        val image = scene.render(sceneNanos).toBufferedImage()
        return if (downsample) image.downsampleByTwo() else image
    }

    companion object {

        /** Supersampling: a cena renderiza em 2x e cada quadro é reduzido à metade. */
        const val SCALE = 2

        /** 10 quadros por segundo — o suficiente para fade e spinner não picotarem. */
        const val FRAME_MILLIS = 100L

        /**
         * Quadros gravados no fim de um movimento antes da pausa longa.
         *
         * A pausa é um único quadro com espera longa; sem estes dois, a animação
         * que ainda estava assentando seria cortada no meio.
         */
        const val SETTLE_FRAMES = 2

        /** Escritores de PNG em paralelo na gravação em fluxo. */
        const val WRITER_THREADS = 2

        /** PNG pendentes no máximo; passou disso, o quadro novo espera a escrita andar. */
        const val WRITE_QUEUE_LIMIT = 4
    }
}

/** Suavização de entrada e saída dos movimentos gravados. */
internal fun smoothStep(progress: Float): Float = progress * progress * (3f - 2f * progress)

/**
 * Mede o conteúdo em [contentHeight] e o desloca em [pan] dentro da cena.
 *
 * É um `Layout` na mão porque os dois modificadores prontos falham aqui:
 * `height` é coagido pelas constraints do pai e nunca passaria da altura da
 * cena, e `requiredHeight` mede alto mas **centraliza** o que sobra — o topo da
 * tela sumia e o deslocamento revelava vazio no rodapé.
 */
@Composable
internal fun PannedViewport(contentHeight: Dp, pan: Dp, content: @Composable () -> Unit) {
    Layout(
        content = content,
        modifier = Modifier.fillMaxSize().clipToBounds()
    ) { measurables, constraints ->
        val height = contentHeight.roundToPx()
        val placeables = measurables.map { measurable ->
            measurable.measure(Constraints.fixed(constraints.maxWidth, height))
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            val top = -pan.roundToPx()
            placeables.forEach { placeable -> placeable.place(0, top) }
        }
    }
}

/**
 * Ponteiro sintético de um roteiro gravado.
 *
 * Um dono só para os dois geradores: o tour e as demos da ajuda desenham o mesmo
 * ponteiro, com a mesma onda de clique, e duas cópias da mesma interpolação
 * divergiriam sem ninguém perceber — o vídeo continuaria saindo.
 */
internal class CursorTrack {

    var pose by mutableStateOf(TourCursorPose(x = 0.dp, y = 0.dp, visible = false))
}

/** Leva o ponteiro até (x, y), com entrada e saída suaves. */
internal fun SceneRecorder.moveCursor(cursor: CursorTrack, x: Dp, y: Dp, durationMillis: Long) {
    val fromX = cursor.pose.x
    val fromY = cursor.pose.y
    animate(durationMillis) { progress ->
        val eased = smoothStep(progress)
        cursor.pose = cursor.pose.copy(
            x = fromX + (x - fromX) * eased,
            y = fromY + (y - fromY) * eased,
            visible = true,
            clickProgress = null
        )
    }
}

/** Onda do clique; [action] dispara no meio dela, não no fim. */
internal fun SceneRecorder.click(cursor: CursorTrack, action: () -> Unit) {
    var fired = false
    animate(CLICK_MILLIS) { progress ->
        if (!fired && progress >= 0.35f) {
            action()
            fired = true
        }
        cursor.pose = cursor.pose.copy(clickProgress = progress)
    }
    cursor.pose = cursor.pose.copy(clickProgress = null)
}

/** Interpola um valor de deslocamento; quem o guarda é o estado do roteiro. */
internal fun SceneRecorder.panValue(from: Dp, to: Dp, durationMillis: Long, apply: (Dp) -> Unit) {
    animate(durationMillis) { progress ->
        apply(from + (to - from) * smoothStep(progress))
    }
}

private const val CLICK_MILLIS = 400L

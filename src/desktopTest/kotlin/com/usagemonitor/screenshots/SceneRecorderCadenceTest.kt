package com.usagemonitor.screenshots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Cadência do gravador no formato de vídeo (#717): 60 fps exatos, com o arredondamento acumulado, e gravação em fluxo
 * para o disco. O GIF da ajuda continua em 100 ms por quadro e com o hold inteiro num quadro só.
 */
class SceneRecorderCadenceTest {

    private fun sixtyFps(sequenceDir: File? = null) =
        SceneRecorder(widthDp = 100, heightDp = 50, downsample = false, sixtyFps = true, sequenceDir = sequenceDir)

    @Test
    fun `o formato de quadros grava 60 fps com a soma de milissegundos arredondada`() {
        val recorder = sixtyFps()
        recorder.setContent { Box(Modifier.fillMaxSize()) }
        try {
            recorder.animate(100L) { }
            val delays = recorder.frames.map { frame -> frame.delayMillis }
            assertEquals(listOf(17, 16, 17, 17, 16, 17), delays, "60 fps: ms arredondados acumulados, 17 e 16 em ciclo")
            assertEquals(100L, recorder.elapsedMillis, "a soma dos quadros bate com o tempo da cena")
        } finally {
            recorder.close()
        }
    }

    @Test
    fun `um hold de 2500 ms no formato de quadros so tem quadros de ate 17 ms e cobre 2500 ms`() {
        val recorder = sixtyFps()
        recorder.setContent { Box(Modifier.fillMaxSize()) }
        try {
            recorder.hold(2_500L)
            assertTrue(
                recorder.frames.all { frame -> frame.delayMillis <= 17 },
                "nenhum quadro passa de 17 ms, veio ${recorder.frames.map { frame -> frame.delayMillis }.distinct()}"
            )
            assertEquals(150, recorder.frameCount, "2500 ms a 60 fps são 150 quadros")
            assertEquals(2_500L, recorder.elapsedMillis, "o hold tem de cobrir 2500 ms")
        } finally {
            recorder.close()
        }
    }

    @Test
    fun `steps json lista o instante de inicio de cada hold em milissegundos`() {
        val dir = Files.createTempDirectory("steps").toFile()
        val recorder = sixtyFps(sequenceDir = dir)
        recorder.setContent { Box(Modifier.fillMaxSize()) }
        try {
            recorder.hold(100L)
            recorder.animate(100L) { }
            recorder.hold(50L)
            recorder.finish()
            assertTrue(File(dir, "steps.json").isFile, "a demo tem de gravar steps.json")
            assertEquals("""[{"atMillis":0},{"atMillis":200}]""", File(dir, "steps.json").readText())
        } finally {
            recorder.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `o formato em fluxo grava 0000 png e frames json sem reter quadros na memoria`() {
        val dir = Files.createTempDirectory("stream").toFile()
        val recorder = sixtyFps(sequenceDir = dir)
        recorder.setContent { Box(Modifier.fillMaxSize()) }
        try {
            recorder.animate(100L) { }
            recorder.finish()
            assertTrue(recorder.frames.isEmpty(), "em fluxo o quadro não fica na lista em memória")
            assertTrue(File(dir, "0000.png").isFile, "o primeiro quadro vai para 0000.png")
            assertTrue(File(dir, "0005.png").isFile, "o sexto quadro vai para 0005.png")
            assertEquals(
                """[{"file":"0000.png","delayMillis":17},{"file":"0001.png","delayMillis":16},""" +
                    """{"file":"0002.png","delayMillis":17},{"file":"0003.png","delayMillis":17},""" +
                    """{"file":"0004.png","delayMillis":16},{"file":"0005.png","delayMillis":17}]""",
                File(dir, "frames.json").readText()
            )
        } finally {
            recorder.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `uma tomada nova em fluxo apaga os quadros da anterior`() {
        val dir = Files.createTempDirectory("take").toFile()
        try {
            val first = sixtyFps(sequenceDir = dir)
            first.setContent { Box(Modifier.fillMaxSize()) }
            first.animate(300L) { }
            first.finish()
            first.close()

            val second = sixtyFps(sequenceDir = dir)
            second.setContent { Box(Modifier.fillMaxSize()) }
            second.animate(100L) { }
            second.finish()
            second.close()

            val expected = (0 until 6).map { index -> "%04d.png".format(index) } + listOf("frames.json", "steps.json")
            assertEquals(expected.sorted(), dir.list()!!.sorted(), "a segunda tomada tem de apagar os 18 quadros da primeira")
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `hold frame at na memoria descarta os quadros depois do indice e segura o quadro do indice`() {
        val recorder = sixtyFps()
        recorder.setContent { Box(Modifier.fillMaxSize()) }
        try {
            recorder.animate(100L) { }
            recorder.holdFrameAt(2, 2_500L)
            assertEquals(
                listOf(17, 16, 17, 2_500),
                recorder.frames.map { frame -> frame.delayMillis },
                "memória: quadros 0..2 mantidos e um quadro de 2500 ms no lugar do resto"
            )
            assertEquals(4, recorder.frameCount, "a contagem acompanha a lista")
            assertEquals(2_550L, recorder.elapsedMillis, "50 ms de quadros mais 2500 ms de espera")
        } finally {
            recorder.close()
        }
    }

    @Test
    fun `hold frame at em fluxo copia o png do indice em quadros de 60 fps e apaga os posteriores`() {
        val dir = Files.createTempDirectory("hold").toFile()
        val recorder = sixtyFps(sequenceDir = dir)
        recorder.setContent { Box(Modifier.fillMaxSize()) }
        try {
            recorder.animate(100L) { }
            recorder.holdFrameAt(2, 2_500L)
            recorder.finish()
            assertEquals(153, recorder.frameCount, "3 quadros mantidos mais 150 cópias de 60 fps")
            assertEquals(2_550L, recorder.elapsedMillis, "50 ms de quadros mais 2500 ms de espera")
            assertTrue(File(dir, "0152.png").isFile, "a última cópia vai para 0152.png")
            assertTrue(!File(dir, "0153.png").exists(), "não há quadro além da última cópia")
            assertTrue(
                File(dir, "0003.png").readBytes().contentEquals(File(dir, "0002.png").readBytes()),
                "a cópia é o PNG do quadro mantido, byte a byte"
            )
            assertEquals("""[{"atMillis":50}]""", File(dir, "steps.json").readText(), "a espera começa depois do quadro 2")
        } finally {
            recorder.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `hold frame at em fluxo apaga os png depois do indice e mantem so os dois quadros`() {
        val dir = Files.createTempDirectory("prune").toFile()
        val recorder = sixtyFps(sequenceDir = dir)
        recorder.setContent { Box(Modifier.fillMaxSize()) }
        try {
            recorder.animate(100L) { }
            recorder.holdFrameAt(0, 16L)
            recorder.finish()
            assertEquals(
                setOf("0000.png", "0001.png", "frames.json", "steps.json"),
                dir.list()!!.toSet(),
                "16 ms são uma cópia; os PNG 0002..0005 da tomada anterior saem do disco"
            )
        } finally {
            recorder.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `finish relanca a falha de uma escrita de quadro e nao grava o manifesto`() {
        val dir = Files.createTempDirectory("fail").toFile()
        val recorder = sixtyFps(sequenceDir = dir)
        recorder.setContent { Box(Modifier.fillMaxSize()) }
        try {
            // Um diretório NÃO vazio no caminho do PNG faz a escrita do quadro 1 falhar (o vazio, o ImageIO sobrescreve).
            File(dir, "0001.png").mkdirs()
            File(dir, "0001.png/keep.txt").writeText("ocupa")
            runCatching { recorder.animate(100L) { } }
            assertFailsWith<IOException>("a falha de escrita tem de sair pelo finish") { recorder.finish() }
        } finally {
            recorder.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `em fluxo o manifesto lista os quadros em ordem e todo png existe depois do finish`() {
        val dir = Files.createTempDirectory("order").toFile()
        val recorder = sixtyFps(sequenceDir = dir)
        recorder.setContent { Box(Modifier.fillMaxSize()) }
        try {
            recorder.animate(667L) { }
            recorder.finish()
            val names = Regex(""""file":"(\d{4}\.png)"""").findAll(File(dir, "frames.json").readText())
                .map { match -> match.groupValues[1] }
                .toList()
            assertEquals((0 until 40).map { index -> "%04d.png".format(index) }, names, "frames.json na ordem da gravação")
            assertTrue(names.all { name -> File(dir, name).isFile }, "todo quadro listado existe em disco")
            assertEquals(667L, recorder.elapsedMillis, "a soma dos atrasos bate com os 667 ms da cena")
        } finally {
            recorder.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `o gif continua com quadros de 100 ms e um quadro longo no hold`() {
        val recorder = SceneRecorder(widthDp = 100, heightDp = 50, downsample = true)
        recorder.setContent { Box(Modifier.fillMaxSize()) }
        try {
            recorder.hold(2_500L)
            assertEquals(
                listOf(100, 100, 2_500),
                recorder.frames.map { frame -> frame.delayMillis },
                "GIF: dois quadros de 100 ms e o hold inteiro num quadro"
            )
        } finally {
            recorder.close()
        }
    }
}

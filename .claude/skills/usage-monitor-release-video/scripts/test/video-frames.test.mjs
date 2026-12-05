import { test } from 'node:test'
import assert from 'node:assert/strict'
import { copyFileSync, existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync } from 'node:fs'
import { createRequire } from 'node:module'
import { tmpdir } from 'node:os'
import { dirname, join } from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { chromePath, toolPaths } from '../setup-tools.mjs'

// Renderizador de quadros (#717, A09): cena screen com sequência de 1000 quadros não cria um <img> por quadro,
// renderFrame(t) devolve promessa que só resolve com o quadro da vez decodificado, e render.mjs espera por ela.
const here = dirname(fileURLToPath(import.meta.url))
const skill = join(here, '..', '..')
const videoHtml = join(skill, 'assets', 'video.html')
const scriptsDir = join(skill, 'scripts')
const fontsDir = join(skill, '..', '..', '..', 'src', 'desktopMain', 'resources', 'fonts')

const FRAME_COUNT = 1000
const DELAY_MILLIS = 40
// 1×1 PNG: o mesmo src para todos os quadros; o que importa é qual <img> está na posição da vez.
const PIXEL = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII='
const MAX_IMAGES = 4

function frameSrc(index) {
    // Um SVG distinto por quadro: nada fica em cache e cada <img> começa de fato pendente.
    const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="4" height="4"><rect width="4" height="4" fill="#${(index * 997 + 4096).toString(16).padStart(6, "0").slice(-6)}"/></svg>`
    return `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`
}

function sequenceData() {
    const sequence = Array.from({ length: FRAME_COUNT }, (_, index) => ({ src: frameSrc(index), delayMillis: DELAY_MILLIS }))
    return {
        lang: 'en',
        label: 'test',
        cues: [],
        timeline: { total: (FRAME_COUNT * DELAY_MILLIS) / 1000, scenes: [{ start: 0, end: (FRAME_COUNT * DELAY_MILLIS) / 1000, voiceAt: 0 }] },
        scenes: [{ id: 'term', kind: 'screen', kicker: 'Demo', headline: 'Quadros', crop: [0, 0, 400, 300], sequence, loop: false }],
    }
}

function browserTools() {
    try {
        const { nodeModules } = toolPaths()
        if (!existsSync(join(nodeModules, 'puppeteer-core'))) return null
        return { nodeModules, executablePath: chromePath() }
    } catch {
        return null
    }
}
const tools = browserTools()
const skipReason = tools ? false : 'sem Chrome ou puppeteer-core (make-video --preview instala as ferramentas)'

// Abre o video.html de verdade (com as fontes do app) num Chrome sem tela, igual ao render.mjs.
async function withPage(data, run) {
    const stage = mkdtempSync(join(tmpdir(), 'video-frames-'))
    try {
        copyFileSync(videoHtml, join(stage, 'video.html'))
        mkdirSync(join(stage, 'fonts'))
        for (const font of readdirSync(fontsDir)) copyFileSync(join(fontsDir, font), join(stage, 'fonts', font))
        const require = createRequire(join(tools.nodeModules, 'noop.js'))
        const puppeteer = require('puppeteer-core')
        const browser = await puppeteer.launch({
            executablePath: tools.executablePath,
            headless: true,
            args: ['--allow-file-access-from-files', '--hide-scrollbars', '--force-color-profile=srgb'],
        })
        try {
            const page = await browser.newPage()
            await page.setViewport({ width: 1080, height: 1920, deviceScaleFactor: 1 })
            await page.goto(pathToFileURL(join(stage, 'video.html')).href, { waitUntil: 'load' })
            await page.evaluate((payload) => window.setup(payload), data)
            return await run(page)
        } finally {
            await browser.close()
        }
    } finally {
        rmSync(stage, { recursive: true, force: true })
    }
}

test('a: cena screen com sequência de 1000 quadros tem no máximo 4 <img>, antes e durante a renderização', { skip: skipReason }, async () => {
    await withPage(sequenceData(), async (page) => {
        const count = () => page.evaluate(() => document.querySelectorAll('img').length)
        const atSetup = await count()
        assert.ok(atSetup <= MAX_IMAGES, `após setup: ${atSetup} <img> para ${FRAME_COUNT} quadros (máximo ${MAX_IMAGES})`)
        for (const t of [0, 5, 12.5, 30, 39.9]) {
            await page.evaluate((time) => window.renderFrame(time), t)
            const during = await count()
            assert.ok(during <= MAX_IMAGES, `em t=${t}: ${during} <img> para ${FRAME_COUNT} quadros (máximo ${MAX_IMAGES})`)
        }
    })
})

test('b: renderFrame(t) devolve promessa que resolve com o quadro da vez já decodificado', { skip: skipReason }, async () => {
    await withPage(sequenceData(), async (page) => {
        // t = 12,5 s cai no quadro 312, que nunca esteve carregado antes deste instante.
        const seen = await page.evaluate(async (t) => {
            const pending = window.renderFrame(t)
            const thenable = typeof pending?.then === 'function'
            await pending
            const visible = [...document.querySelectorAll('img')].filter((img) => img.style.visibility === 'visible')
            const shown = visible[0]
            return { thenable, visible: visible.length, frame: shown?.dataset.frame, complete: shown?.complete, width: shown?.naturalWidth }
        }, 12.5)
        assert.ok(seen.thenable, 'renderFrame(t) devolve promessa (then)')
        assert.equal(seen.visible, 1, 'exatamente um <img> visível')
        assert.equal(seen.frame, '312', 'o <img> visível é o quadro da vez')
        assert.ok(seen.complete && seen.width > 0, 'o quadro da vez está decodificado quando a promessa resolve')
    })
})

test('c: render.mjs espera renderFrame antes do screenshot', () => {
    const source = readFileSync(join(scriptsDir, 'render.mjs'), 'utf8')
    const body = source.match(/(?:async )?function capture\(page, t\) \{([\s\S]*?)\n\}/)
    assert.ok(body, 'render.mjs define capture(page, t)')
    const evaluateAt = body[1].indexOf('await page.evaluate')
    assert.ok(evaluateAt >= 0, 'capture espera page.evaluate(renderFrame) com await')
    assert.match(body[1], /window\.renderFrame\(time\)/, 'capture chama renderFrame')
    assert.ok(evaluateAt < body[1].indexOf('screenshot'), 'o screenshot vem depois da espera')
})

test('d: nenhum %03d nos scripts da skill nem no video.html; a numeração dos quadros é %04d', () => {
    const files = [join(skill, 'assets', 'video.html'), ...readdirSync(scriptsDir).filter((name) => name.endsWith('.mjs')).map((name) => join(scriptsDir, name))]
    for (const file of files) {
        assert.ok(!readFileSync(file, 'utf8').includes('%03d'), `${file} ainda tem %03d`)
    }
    assert.match(readFileSync(join(scriptsDir, 'make-video.mjs'), 'utf8'), /%04d\.png/)
})

test('e: enquanto o quadro da vez não carrega, o último quadro carregado continua visível', { skip: skipReason }, async () => {
    await withPage(sequenceData(), async (page) => {
        await page.evaluate((t) => window.renderFrame(t), 0)
        // Sem await: o quadro 312 acabou de ser pedido e ainda não carregou.
        const seen = await page.evaluate((t) => {
            window.renderFrame(t)
            const visible = [...document.querySelectorAll('img')].filter((img) => img.style.visibility === 'visible')
            const shown = visible[0]
            return { visible: visible.length, frame: shown?.dataset.frame, complete: shown?.complete, width: shown?.naturalWidth }
        }, 12.5)
        assert.equal(seen.visible, 1, 'exatamente um <img> visível')
        assert.ok(seen.complete && seen.width > 0, `logo após renderFrame(12.5) sem await, o <img> visível (quadro ${seen.frame}) está vazio: ainda não carregou`)
    })
})

// Trilha da release (#717): o audio.py do social-video, chamado pelo python do venv, com a linha do tempo do release.
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { buildTimeline, RELEASE_PACING } from '../timeline.mjs'
import { musicVariant, releaseScript } from '../music.mjs'

const here = dirname(fileURLToPath(import.meta.url))
const scenes = [
    { id: 'a', lines: { en: { text: 'x' }, pt: { text: 'x' } } },
    { id: 'b', lines: { en: { text: 'y' }, pt: { text: 'y' } } },
    { id: 'c', lines: { en: { text: 'z' }, pt: { text: 'z' } } },
]
const timeline = buildTimeline(scenes, { en: { a: 2, b: 2, c: 2 }, pt: { a: 2.5, b: 2, c: 2 } }, RELEASE_PACING)

test('roteiro do audio.py: beats contíguos cobrindo o vídeo inteiro, sem cues (sem sfx)', () => {
    const script = releaseScript({ version: 'v42.3.0', language: 'pt', timeline })
    assert.equal(script.variant, musicVariant('v42.3.0', 'pt'))
    assert.equal(script.duration, timeline.total)
    assert.deepEqual(script.cues, [])
    assert.equal(script.beats.length, scenes.length)
    assert.equal(script.beats[0].start, 0)
    for (let i = 0; i < script.beats.length - 1; i += 1) {
        assert.ok(Math.abs(script.beats[i].end - script.beats[i + 1].start) < 1e-9, `beat ${i} contíguo`)
    }
    assert.ok(Math.abs(script.beats.at(-1).end - timeline.total) < 1e-9)
})

test('variante: minúscula, sem ponto, aceita pelo regex do audio.py; uma por idioma', () => {
    assert.match(musicVariant('v42.3.0', 'pt'), /^[a-z0-9][a-z0-9-]*$/)
    assert.notEqual(musicVariant('v42.3.0', 'en'), musicVariant('v42.3.0', 'pt'))
})

test('o audio.py do social-video existe e a música é chamada com o python do venv (toolPaths)', () => {
    const audio = join(here, '..', '..', '..', 'usage-monitor-social-video', 'scripts', 'audio.py')
    assert.ok(existsSync(audio), audio)
    const source = readFileSync(join(here, '..', 'music.mjs'), 'utf8')
    assert.match(source, /toolPaths\(\)\.python/)
    assert.match(source, /'--variant'/)
})

// Trilha da release (#717): o audio.py do social-video, chamado pelo python do venv, com a linha do tempo do release.
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { buildTimeline, RELEASE_PACING } from '../timeline.mjs'
import { harmonyOf, musicVariant, releaseScript } from '../music.mjs'

const here = dirname(fileURLToPath(import.meta.url))
const scenes = [
    { id: 'a', kind: 'title', lines: { en: { text: 'x' }, pt: { text: 'x' } } },
    { id: 'b', kind: 'screen', lines: { en: { text: 'y' }, pt: { text: 'y' } } },
    { id: 'c', kind: 'closing', lines: { en: { text: 'z' }, pt: { text: 'z' } } },
]
const timeline = buildTimeline(scenes, { en: { a: 2, b: 2, c: 2 }, pt: { a: 2.5, b: 2, c: 2 } }, RELEASE_PACING)

// Linha do tempo mínima: só start, end e total, que é o que releaseScript lê.
function timelineOf(durations) {
    let cursor = 0
    const timed = durations.map((seconds, index) => {
        const scene = { id: `s${index}`, start: cursor, end: cursor + seconds }
        cursor = scene.end
        return scene
    })
    return { total: cursor, scenes: timed }
}

const kindsOf = (list) => list.map((kind, index) => ({ id: `s${index}`, kind }))
const KINDS_8 = ['title', 'screen', 'screen', 'screen', 'screen', 'screen', 'list', 'closing']
const DURATIONS_8 = [9.2, 21.5, 24.7, 20.6, 29.1, 12.0, 8.9, 8.1]

test('roteiro do audio.py: beats contíguos cobrindo o vídeo inteiro, sem cues (sem sfx)', () => {
    const script = releaseScript({ version: 'v42.3.0', language: 'pt', timeline, scenes })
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

test('clímax: exatamente um beat com climax true, no meio, na cena screen mais longa (8 cenas: beat 4)', () => {
    const script = releaseScript({ version: 'v42.3.0', language: 'pt', timeline: timelineOf(DURATIONS_8), scenes: kindsOf(KINDS_8) })
    const climaxes = script.beats.flatMap((beat, index) => (beat.climax === true ? [index] : []))
    assert.deepEqual(climaxes, [4])
    const chords = harmonyOf(8, 4).map((chord) => [...new Set(chord.map((midi) => midi % 12))].sort((a, b) => a - b).join(','))
    for (let i = 1; i < chords.length; i += 1) assert.notEqual(chords[i], chords[i - 1], `harmonia muda entre os beats ${i - 1} e ${i}`)
})

test('clímax: 4 cenas continuam válidas (a screen mais longa, beat 2)', () => {
    const script = releaseScript({
        version: 'v42.3.0', language: 'pt', timeline: timelineOf([9, 20, 25, 8]), scenes: kindsOf(['title', 'screen', 'screen', 'closing']),
    })
    const climaxes = script.beats.flatMap((beat, index) => (beat.climax === true ? [index] : []))
    assert.deepEqual(climaxes, [2])
})

test('clímax: sem nenhuma cena screen que sirva (acorde repetido no vizinho) falha com mensagem clara', () => {
    assert.throws(
        () => releaseScript({
            version: 'v42.3.0', language: 'pt', timeline: timelineOf(DURATIONS_8), scenes: kindsOf(['title', 'list', 'list', 'list', 'list', 'screen', 'screen', 'closing']),
        }),
        /nenhuma cena screen/,
    )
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

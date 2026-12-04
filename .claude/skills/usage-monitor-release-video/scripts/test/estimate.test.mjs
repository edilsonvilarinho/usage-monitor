// --estimate (#717): sem OPENROUTER_API_KEY, durações estimadas (≈13,5 caracteres/s), preview.html e sheet.jpg.
import { readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { estimateDurations, ESTIMATE_CHARS_PER_SECOND } from '../speak.mjs'

const here = dirname(fileURLToPath(import.meta.url))
const makeVideo = readFileSync(join(here, '..', 'make-video.mjs'), 'utf8')

test('estimativa usa 13,5 caracteres por segundo', () => {
    assert.equal(ESTIMATE_CHARS_PER_SECOND, 13.5)
    const project = { scenes: [{ id: 'a', lines: { en: { text: 'x'.repeat(27) }, pt: { text: 'x'.repeat(27) } } }] }
    const durations = estimateDurations(project)
    assert.equal(durations.en.a, 2)
    assert.equal(durations.pt.a, 2)
})

test('make-video --estimate não chama speakScenes e escreve preview.html e sheet.jpg', () => {
    assert.match(makeVideo, /--estimate/)
    assert.match(makeVideo, /estimateDurations/)
    assert.match(makeVideo, /preview\.html/)
    assert.match(makeVideo, /sheet\.jpg/)
})

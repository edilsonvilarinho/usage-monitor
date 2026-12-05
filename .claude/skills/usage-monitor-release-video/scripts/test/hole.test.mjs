// Buraco negro da transição (#717): grande só na abertura, um deslize para o canto superior direito,
// nunca espiral entre cenas e nunca cresce de novo.
import { readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { test } from 'node:test'
import assert from 'node:assert/strict'

const here = dirname(fileURLToPath(import.meta.url))
const html = readFileSync(join(here, '..', '..', 'assets', 'video.html'), 'utf8')

test('a cena que sai não gira em espiral (sem rotate proporcional ao pull)', () => {
    assert.doesNotMatch(html, /rotate\(\$\{25 \* phase\.pull\}deg\)/)
    assert.doesNotMatch(html, /scale\(\$\{1 - 0\.96 \* phase\.pull\}\)/)
})

test('o buraco tem um canto superior direito fixo, depois da abertura', () => {
    assert.match(html, /const HOLE_CORNER\s*=\s*\{\s*x:\s*\d+,\s*y:\s*\d+/)
})

test('o buraco desliza para o canto e não volta a crescer', () => {
    assert.match(html, /function holdSize\(|corner/)
    assert.doesNotMatch(html, /size:\s*Math\.min\(1,\s*transition\.progress/)
})

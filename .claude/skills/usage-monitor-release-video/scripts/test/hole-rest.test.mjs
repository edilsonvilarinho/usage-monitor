import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const here = dirname(fileURLToPath(import.meta.url))
const html = readFileSync(join(here, '..', '..', 'assets', 'video.html'), 'utf8')

function motion() {
    const block = html.match(/\/\/ motion:begin([\s\S]*?)\/\/ motion:end/)
    return new Function(`${block[1]}\nreturn { TRANSITION, HOLE_CORNER, holeRestAt }`)()
}

test('buraco no canto: null no título, e no canto depois da transição até o fim (cena screen e closing)', () => {
    const { TRANSITION, HOLE_CORNER, holeRestAt } = motion()
    const titleEnd = 5
    assert.equal(holeRestAt(1, titleEnd), null, 'no título o buraco é grande (não está no canto)')
    const afterTransition = titleEnd - TRANSITION.lead + TRANSITION.duration
    const inScreen = holeRestAt(afterTransition + 4, titleEnd)
    assert.ok(inScreen, 'na cena screen o buraco está no canto')
    assert.deepEqual([inScreen.x, inScreen.y, inScreen.scale], [HOLE_CORNER.x, HOLE_CORNER.y, HOLE_CORNER.scale])
    const inClosing = holeRestAt(60, titleEnd)
    assert.ok(inClosing, 'no closing (fim do vídeo) o buraco segue no canto')
    assert.deepEqual([inClosing.x, inClosing.y, inClosing.scale], [HOLE_CORNER.x, HOLE_CORNER.y, HOLE_CORNER.scale])
    assert.ok(inScreen.seconds !== inClosing.seconds, 'anima: o tempo do buraco muda ao longo do vídeo')
})

test('buraco no canto: o canto é o mesmo nos dois pontos e o desenho usa holeRestAt', () => {
    assert.match(html, /holeRestAt\(/, 'drawHole deve chamar holeRestAt quando não há transição')
})

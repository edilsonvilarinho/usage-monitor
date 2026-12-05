// Mixagem da release (#717, #725): só a voz, sem trilha e sem sfx; loudnorm em duas passagens a -14 LUFS, TP -1,5 dBTP.
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { parseLoudnorm, releaseMeasureArgs, releaseMixArgs, RELEASE_TARGET } from '../mix.mjs'

const base = {
    silent: '/tmp/silent.mp4', voices: [{ path: '/tmp/a.wav', at: 0 }], total: 30, output: '/tmp/out.mp4',
}
const measured = { input_i: '-20.00', input_tp: '-4.00', input_lra: '6.00', input_thresh: '-30.00', target_offset: '0.10' }
const joined = releaseMixArgs({ ...base, measured }).join(' ')
const measureJoined = releaseMeasureArgs(base).join(' ')

// Entradas (-i) de uma lista de argumentos do ffmpeg, na ordem em que aparecem.
const inputsOf = (args) => args.flatMap((arg, index) => (arg === '-i' ? [args[index + 1]] : []))

test('sem trilha: as duas passagens recebem só o vídeo mudo e as vozes como entrada', () => {
    for (const args of [releaseMixArgs({ ...base, measured }), releaseMeasureArgs(base)]) {
        assert.deepEqual(inputsOf(args), ['/tmp/silent.mp4', '/tmp/a.wav'])
        assert.doesNotMatch(args.join(' '), /music/)
    }
})

test('sem trilha no filtro: o amix recebe só as vozes e nenhuma entrada de música', () => {
    const args = releaseMixArgs({ ...base, measured })
    const filter = args[args.indexOf('-filter_complex') + 1]
    assert.match(filter, /\[1:a\]aresample=48000,adelay=0:all=1\[v0\]/)
    assert.match(filter, /\[v0\]amix=inputs=1:normalize=0/)
    assert.doesNotMatch(filter, /\[2:a\]/)
    assert.doesNotMatch(filter, /\[m\]/)
})

test('sem drone (lavfi sine) e sem sfx, nas duas passagens', () => {
    for (const text of [joined, measureJoined]) {
        assert.doesNotMatch(text, /sine=/)
        assert.doesNotMatch(text, /sfx/)
        assert.doesNotMatch(text, /lowpass=f=180/)
    }
})

test('loudnorm a -14 LUFS com TP abaixo de -1 dBTP, na medição e na aplicação', () => {
    assert.equal(RELEASE_TARGET.I, -14)
    assert.ok(RELEASE_TARGET.TP < -1)
    assert.match(joined, /loudnorm=I=-14:TP=-1\.5:LRA=11/)
    assert.match(measureJoined, /loudnorm=I=-14:TP=-1\.5:LRA=11:print_format=json/)
})

test('duas passagens: a medição não grava vídeo; a aplicação usa as medições em modo linear', () => {
    assert.match(measureJoined, /-f null -$/)
    assert.doesNotMatch(measureJoined, /out\.mp4/)
    assert.match(joined, /measured_I=-20\.00:measured_TP=-4\.00:measured_LRA=6\.00:measured_thresh=-30\.00:offset=0\.10:linear=true/)
})

test('sem a medição, a mixagem não sai (a passagem 1 é obrigatória)', () => {
    assert.throws(() => releaseMixArgs(base), /medição/)
})

test('parseLoudnorm lê o JSON do fim do log do ffmpeg e recusa log sem medição', () => {
    const log = 'frame= 10\n[Parsed_loudnorm_0 @ 0x1] \n{\n\t"input_i" : "-20.00",\n\t"input_tp" : "-4.00",\n'
        + '\t"input_lra" : "6.00",\n\t"input_thresh" : "-30.00",\n\t"target_offset" : "0.10"\n}\n'
    assert.equal(parseLoudnorm(log).input_i, '-20.00')
    assert.throws(() => parseLoudnorm('sem json'), /medições/)
})

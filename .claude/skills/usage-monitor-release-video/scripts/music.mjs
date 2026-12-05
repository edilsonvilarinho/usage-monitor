// Trilha da release (#717): o audio.py da social-video (Pulso de sonda), chamado pelo python do venv.
// Lê <variant>.js com window.WF_SCRIPT (duration, beats contíguos, cues). Sem sfx: cues sempre vazio.
import { execFileSync } from 'node:child_process'
import { copyFileSync, existsSync, mkdirSync, rmSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { toolPaths } from './setup-tools.mjs'

const here = dirname(fileURLToPath(import.meta.url))
export const AUDIO_SCRIPT = join(here, '..', '..', 'usage-monitor-social-video', 'scripts', 'audio.py')

// Espelho de audio.py (PROG, CLIMAX, RESOLVE, beat_roles e chords_for), só para escolher o clímax sem harmonia repetida.
const PROG = [
    [45, 52, 57, 60],
    [46, 53, 58, 62],
    [45, 52, 57, 60],
    [43, 50, 55, 58],
    [53, 56, 59, 65],
    [52, 56, 59, 62, 66],
    [45, 52, 57, 60, 64],
    [46, 52, 58, 64],
]
const CLIMAX = [40, 47, 56, 62, 66]
const RESOLVE = [33, 45, 52, 57, 60, 64]
const MIN_BEATS = 3

export function musicVariant(version, language) {
    return `${version.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '')}-${language}`
}

// Acorde de cada beat (notas MIDI) com o clímax na posição `peak`: abertura, meio e resolução como em audio.py.
export function harmonyOf(count, peak) {
    const chords = []
    let cursor = 0
    for (let i = 0; i < count; i += 1) {
        if (i === peak) chords.push(CLIMAX)
        else if (i === count - 1) chords.push(RESOLVE)
        else {
            chords.push(PROG[cursor % PROG.length])
            cursor += 1
        }
    }
    return chords
}

// Classes de altura de cada acorde, ordenadas: dois acordes com a mesma chave têm a mesma pcs() do audio.py.
const pitchKey = (chord) => [...new Set(chord.map((midi) => midi % 12))].sort((a, b) => a - b).join(',')

// A cena screen mais longa cujo clímax não repete a harmonia de nenhum vizinho; empate, a primeira.
export function pickClimax(kinds, durations) {
    const last = kinds.length - 1
    let best = -1
    for (let i = 1; i < last; i += 1) {
        if (kinds[i] !== 'screen') continue
        const keys = harmonyOf(kinds.length, i).map(pitchKey)
        if (keys.some((key, j) => j > 0 && key === keys[j - 1])) continue
        if (best < 0 || durations[i] > durations[best]) best = i
    }
    if (best < 0) {
        throw new Error('música: nenhuma cena screen do meio serve de clímax (sem acorde igual ao vizinho); ' +
            'acrescente uma cena screen entre as outras ou troque a ordem das cenas')
    }
    return best
}

// Beats contíguos: cada beat começa onde o anterior termina e o último fecha o vídeo inteiro.
// scenes: as cenas do roteiro (com kind), na mesma ordem de timeline.scenes; o clímax vai no beat escolhido por pickClimax.
export function releaseScript({ version, language, timeline, scenes }) {
    const timed = timeline.scenes
    if (!Array.isArray(scenes) || scenes.length !== timed.length) {
        throw new Error('música: releaseScript precisa das cenas do roteiro (com kind), na ordem da linha do tempo')
    }
    if (timed.length < MIN_BEATS) throw new Error(`música: roteiro com menos de ${MIN_BEATS} cenas`)
    const beats = timed.map((scene, index) => ({
        start: index === 0 ? 0 : timed[index - 1].end,
        end: index === timed.length - 1 ? timeline.total : scene.end,
    }))
    const durations = beats.map((beat) => beat.end - beat.start)
    beats[pickClimax(scenes.map((scene) => scene.kind), durations)].climax = true
    return { variant: musicVariant(version, language), duration: timeline.total, beats, cues: [] }
}

// Grava <dir>/<language>.wav (a trilha do audio.py) e devolve o caminho.
export function renderMusic({ dir, version, language, timeline, scenes }) {
    mkdirSync(dir, { recursive: true })
    const script = releaseScript({ version, language, timeline, scenes })
    writeFileSync(join(dir, `${script.variant}.js`), `window.WF_SCRIPT = ${JSON.stringify(script, null, 2)};\n`)
    execFileSync(toolPaths().python, [AUDIO_SCRIPT, '--work', dir, '--variant', script.variant], { stdio: 'inherit' })
    const music = join(dir, `${script.variant}-music.wav`)
    if (!existsSync(music)) throw new Error(`audio.py não gravou ${music}`)
    const out = join(dir, `${language}.wav`)
    copyFileSync(music, out)
    rmSync(music, { force: true })
    rmSync(join(dir, `${script.variant}-sfx.wav`), { force: true })
    return out
}

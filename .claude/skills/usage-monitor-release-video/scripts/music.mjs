// Trilha da release (#717): o audio.py da social-video (Pulso de sonda), chamado pelo python do venv.
// Lê <variant>.js com window.WF_SCRIPT (duration, beats contíguos, cues). Sem sfx: cues sempre vazio.
import { execFileSync } from 'node:child_process'
import { copyFileSync, existsSync, mkdirSync, rmSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { toolPaths } from './setup-tools.mjs'

const here = dirname(fileURLToPath(import.meta.url))
export const AUDIO_SCRIPT = join(here, '..', '..', 'usage-monitor-social-video', 'scripts', 'audio.py')

export function musicVariant(version, language) {
    return `${version.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '')}-${language}`
}

// Beats contíguos: cada beat começa onde o anterior termina e o último fecha o vídeo inteiro.
export function releaseScript({ version, language, timeline }) {
    const scenes = timeline.scenes
    const beats = scenes.map((scene, index) => ({
        start: index === 0 ? 0 : scenes[index - 1].end,
        end: index === scenes.length - 1 ? timeline.total : scene.end,
    }))
    return { variant: musicVariant(version, language), duration: timeline.total, beats, cues: [] }
}

// Grava <dir>/<language>.wav (a trilha do audio.py) e devolve o caminho.
export function renderMusic({ dir, version, language, timeline }) {
    mkdirSync(dir, { recursive: true })
    const script = releaseScript({ version, language, timeline })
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

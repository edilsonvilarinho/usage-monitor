// Mixagem da release (#717): voz + trilha do audio.py, sem drone e sem sfx.
// Loudnorm em duas passagens, como o render.mjs da social-video: medir (passagem 1), aplicar (passagem 2).
import { spawnSync } from 'node:child_process'

export const RELEASE_TARGET = { I: -14, TP: -1.5, LRA: 11 }
const LOUD = `loudnorm=I=${RELEASE_TARGET.I}:TP=${RELEASE_TARGET.TP}:LRA=${RELEASE_TARGET.LRA}`
const MEASURED_KEYS = ['input_i', 'input_tp', 'input_lra', 'input_thresh', 'target_offset']

function inputArgs({ silent, voices, music }) {
    return ['-i', silent, ...voices.flatMap((voice) => ['-i', voice.path]), '-i', music]
}

// Entradas: 0 = vídeo mudo, 1..n = vozes (com atraso), n+1 = trilha. Saída: só o áudio.
function audioGraph({ voices, music }, tail) {
    const parts = voices.map((voice, index) =>
        `[${index + 1}:a]aresample=48000,adelay=${Math.round(voice.at * 1000)}:all=1[v${index}]`)
    parts.push(`[${voices.length + 1}:a]aresample=48000[m]`)
    const labels = voices.map((_, index) => `[v${index}]`).join('') + '[m]'
    return `${parts.join(';')};${labels}amix=inputs=${voices.length + 1}:normalize=0,${tail}`
}

// Passagem 1: mede o áudio com o loudnorm (JSON no stderr); não grava vídeo.
export function releaseMeasureArgs(job) {
    const filter = audioGraph(job, `${LOUD}:print_format=json[audio]`)
    return ['-hide_banner', '-nostats', ...inputArgs(job), '-filter_complex', filter, '-map', '[audio]', '-f', 'null', '-']
}

// Passagem 2: aplica o loudnorm linear com as medições da passagem 1 e grava o vídeo.
export function releaseMixArgs({ silent, voices, music, total, output, measured }) {
    if (!measured) throw new Error('a mixagem precisa da medição da passagem 1 (releaseMeasureArgs / measureRelease)')
    const linear = `${LOUD}:measured_I=${measured.input_i}:measured_TP=${measured.input_tp}`
        + `:measured_LRA=${measured.input_lra}:measured_thresh=${measured.input_thresh}`
        + `:offset=${measured.target_offset}:linear=true`
    const filter = audioGraph({ voices, music }, `${linear},aresample=48000,apad[audio]`)
    return ['-v', 'error', '-y', ...inputArgs({ silent, voices, music }), '-filter_complex', filter,
        '-map', '0:v', '-map', '[audio]', '-c:v', 'copy', '-c:a', 'aac', '-b:a', '192k',
        '-t', total.toFixed(3), '-movflags', '+faststart', output]
}

// Lê o JSON que o loudnorm imprime no fim do log do ffmpeg.
export function parseLoudnorm(stderr) {
    const start = stderr.lastIndexOf('{')
    const end = stderr.lastIndexOf('}')
    let data = null
    try {
        data = start >= 0 && end > start ? JSON.parse(stderr.slice(start, end + 1)) : null
    } catch {
        data = null
    }
    if (!data) throw new Error('loudnorm não devolveu as medições (JSON ausente no log do ffmpeg)')
    for (const key of MEASURED_KEYS) {
        if (data[key] === undefined) throw new Error(`loudnorm sem ${key}: medições incompletas`)
    }
    return data
}

export function measureRelease(job) {
    const run = spawnSync('ffmpeg', releaseMeasureArgs(job), { encoding: 'utf8' })
    if (run.status !== 0) throw new Error(`ffmpeg (medição do loudnorm) falhou: ${String(run.stderr).slice(-400)}`)
    return parseLoudnorm(run.stderr)
}

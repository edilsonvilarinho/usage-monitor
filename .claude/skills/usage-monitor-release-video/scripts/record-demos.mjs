// Grava as demos de vídeo em JVMs paralelas (A11, #717). Cada demo e idioma é uma JVM do gerador
// HelpMediaGeneratorKt (`--frames`). O gargalo é o render da cena, que é sequencial dentro de uma JVM;
// várias JVMs usam os outros núcleos. Concorrência = max(1, floor(núcleos / 2)).
//
// Uso: node record-demos.mjs --lang pt,en --topic video-a,video-b   (--lang padrão: pt,en)
// Compila uma vez pelo Gradle (tarefa videoMediaClasspath, que grava build/video-media/classpath.json com o
// java da toolchain e o classpath de generateVideoMedia). Falha de qualquer JVM sai com código ≠ 0.
import { execFileSync, spawn } from 'node:child_process'
import { createWriteStream, mkdirSync, readFileSync } from 'node:fs'
import { availableParallelism } from 'node:os'
import { join } from 'node:path'
import { pathToFileURL } from 'node:url'

export const GENERATOR = 'com.usagemonitor.screenshots.HelpMediaGeneratorKt'
const LANGUAGES = ['pt', 'en']

function option(argv, name) {
    const inline = argv.find((arg) => arg.startsWith(`${name}=`))
    if (inline) return inline.slice(name.length + 1)
    const index = argv.indexOf(name)
    return index >= 0 ? argv[index + 1] : undefined
}

const list = (text) => text.split(',').map((part) => part.trim()).filter(Boolean)

export function parseArgs(argv) {
    const langs = list(option(argv, '--lang') ?? LANGUAGES.join(','))
    const topics = list(option(argv, '--topic') ?? '')
    if (topics.length === 0) throw new Error('Falta --topic <ids>, por exemplo --topic video-tui-subagents')
    for (const lang of langs) {
        if (!LANGUAGES.includes(lang)) throw new Error(`Idioma desconhecido: ${lang} (use pt ou en)`)
    }
    return { langs, topics }
}

// Uma tarefa por idioma e tema: idioma por fora, tema por dentro.
export function buildJobs(langs, topics) {
    const jobs = []
    for (const lang of langs) {
        for (const topic of topics) jobs.push({ lang, topic })
    }
    return jobs
}

// Metade dos núcleos, arredondada para baixo, e pelo menos uma.
export function concurrencyFor(cores) {
    return Math.max(1, Math.floor(cores / 2))
}

export function javaArgs(job, { classpath, out }) {
    return ['-cp', classpath, GENERATOR, out, '--frames', `--language=${job.lang}`, `--topic=${job.topic}`]
}

// Roda as tarefas com no máximo `limit` ao mesmo tempo. `runJob(job)` devolve o código de saída.
// Devolve { job, code, seconds } na ordem das tarefas; exceção conta como código 1.
export async function runJobs(jobs, limit, runJob) {
    const results = new Array(jobs.length)
    let next = 0
    const worker = async () => {
        while (next < jobs.length) {
            const index = next
            next += 1
            const job = jobs[index]
            const started = Date.now()
            let code
            try {
                code = await runJob(job)
            } catch (error) {
                console.error(`[${job.lang} ${job.topic}] ${error.message}`)
                code = 1
            }
            results[index] = { job, code, seconds: (Date.now() - started) / 1000 }
        }
    }
    await Promise.all(Array.from({ length: Math.min(limit, jobs.length) }, worker))
    return results
}

export function exitCodeFor(results) {
    return results.every((result) => result.code === 0) ? 0 : 1
}

function repoRoot() {
    return execFileSync('git', ['rev-parse', '--show-toplevel'], { encoding: 'utf8' }).trim()
}

function prepareClasspath(root) {
    const win = process.platform === 'win32'
    execFileSync(join(root, win ? 'gradlew.bat' : 'gradlew'), ['videoMediaClasspath', '-q'], {
        cwd: root,
        stdio: 'inherit',
        shell: win,
    })
    return JSON.parse(readFileSync(join(root, 'build', 'video-media', 'classpath.json'), 'utf8'))
}

function runJava(root, out, job, { java, classpath }) {
    const logs = join(out, 'record-logs')
    mkdirSync(logs, { recursive: true })
    const logPath = join(logs, `${job.lang}-${job.topic}.log`)
    const log = createWriteStream(logPath)
    return new Promise((resolve, reject) => {
        const child = spawn(java, javaArgs(job, { classpath, out }), { cwd: root, stdio: ['ignore', 'pipe', 'pipe'] })
        child.stdout.pipe(log, { end: false })
        child.stderr.pipe(log, { end: false })
        child.on('error', (error) => {
            log.end()
            reject(error)
        })
        child.on('close', (code) => {
            log.end()
            if ((code ?? 1) !== 0) console.error(`[${job.lang} ${job.topic}] saída em ${logPath}`)
            resolve(code ?? 1)
        })
    })
}

async function main(argv) {
    const { langs, topics } = parseArgs(argv)
    const jobs = buildJobs(langs, topics)
    const root = repoRoot()
    const out = join(root, 'build', 'video-media')
    mkdirSync(out, { recursive: true })
    const toolchain = prepareClasspath(root)
    const limit = concurrencyFor(availableParallelism())
    console.log(`${jobs.length} gravação(ões), até ${limit} JVM(s) ao mesmo tempo`)
    const started = Date.now()
    const results = await runJobs(jobs, limit, (job) => runJava(root, out, job, toolchain))
    for (const { job, code, seconds } of results) {
        console.log(`[${job.lang} ${job.topic}] exit ${code} em ${seconds.toFixed(1)} s`)
    }
    const total = (Date.now() - started) / 1000
    console.log(`Total: ${results.length} gravação(ões) em ${total.toFixed(1)} s, código ${exitCodeFor(results)}`)
    return exitCodeFor(results)
}

if (import.meta.url === pathToFileURL(process.argv[1] ?? '').href) {
    main(process.argv.slice(2))
        .then((code) => { process.exitCode = code })
        .catch((error) => {
            console.error(error.message)
            process.exitCode = 1
        })
}

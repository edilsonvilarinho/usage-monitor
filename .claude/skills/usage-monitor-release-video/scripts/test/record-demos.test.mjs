import { test } from 'node:test'
import assert from 'node:assert/strict'
import { buildJobs, concurrencyFor, exitCodeFor, javaArgs, runJobs } from '../record-demos.mjs'

test('buildJobs: uma tarefa por idioma e tema, idioma por fora', () => {
    assert.deepEqual(buildJobs(['pt', 'en'], ['video-a', 'video-b']), [
        { lang: 'pt', topic: 'video-a' },
        { lang: 'pt', topic: 'video-b' },
        { lang: 'en', topic: 'video-a' },
        { lang: 'en', topic: 'video-b' },
    ])
})

test('concurrencyFor: metade dos núcleos, arredondada para baixo, nunca menos de 1', () => {
    assert.equal(concurrencyFor(16), 8)
    assert.equal(concurrencyFor(7), 3)
    assert.equal(concurrencyFor(3), 1)
    assert.equal(concurrencyFor(1), 1)
    assert.equal(concurrencyFor(0), 1)
})

test('javaArgs: classpath, classe do gerador, saída, --frames, idioma e tema', () => {
    const args = javaArgs({ lang: 'pt', topic: 'video-tui-subagents' }, { classpath: 'C:\\cp.jar', out: '/build/video-media' })
    assert.deepEqual(args, [
        '-cp', 'C:\\cp.jar',
        'com.usagemonitor.screenshots.HelpMediaGeneratorKt',
        '/build/video-media',
        '--frames',
        '--language=pt',
        '--topic=video-tui-subagents',
    ])
})

test('runJobs: respeita o limite de simultâneas e devolve código e tempo de cada tarefa', async () => {
    const jobs = [1, 2, 3, 4, 5].map((n) => ({ lang: 'pt', topic: `t${n}` }))
    let inFlight = 0
    let peak = 0
    const results = await runJobs(jobs, 2, async () => {
        inFlight += 1
        peak = Math.max(peak, inFlight)
        await new Promise((resolve) => setTimeout(resolve, 5))
        inFlight -= 1
        return 0
    })
    assert.equal(peak, 2)
    assert.equal(results.length, 5)
    assert.deepEqual(results.map((r) => r.job.topic), ['t1', 't2', 't3', 't4', 't5'])
    assert.ok(results.every((r) => r.code === 0 && typeof r.seconds === 'number'))
})

test('exitCodeFor: qualquer tarefa com código diferente de 0 faz a rodada sair com código diferente de 0', () => {
    const ok = { job: { lang: 'pt', topic: 'a' }, code: 0, seconds: 1 }
    const failed = { job: { lang: 'en', topic: 'a' }, code: 1, seconds: 2 }
    assert.equal(exitCodeFor([ok, ok]), 0)
    assert.notEqual(exitCodeFor([ok, failed]), 0)
})

test('runJobs + exitCodeFor: uma tarefa que falha derruba a rodada inteira', async () => {
    const jobs = [{ lang: 'pt', topic: 'a' }, { lang: 'pt', topic: 'b' }]
    const results = await runJobs(jobs, 2, async (job) => (job.topic === 'b' ? 3 : 0))
    assert.notEqual(exitCodeFor(results), 0)
})

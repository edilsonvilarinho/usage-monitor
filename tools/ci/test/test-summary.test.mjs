// Testes do resumo de suite (#706, A05): a CLI real roda sobre uma pasta temporária com XML JUnit.
// Nenhuma rede; a única escrita fora do pool de testes é o arquivo de saída dentro da pasta temporária.
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const SCRIPT = fileURLToPath(new URL('../test-summary.mjs', import.meta.url))

// Um `<testsuite>` com `tests` casos, no formato que o Gradle e o vitest escrevem.
const junit = (tests) =>
    `<?xml version="1.0"?>\n<testsuites><testsuite name="S${tests}" tests="${tests}" failures="0" errors="0" skipped="0" time="0.1">` +
    `<testcase classname="S${tests}" name="t" time="0.1"/></testsuite></testsuites>\n`

// Cria a árvore {caminho relativo: quantidade de testes}, roda o corpo e apaga a pasta.
function withTree(files, body) {
    const dir = mkdtempSync(join(tmpdir(), 'test-summary-'))
    try {
        for (const [relative, tests] of Object.entries(files)) {
            const path = join(dir, relative)
            mkdirSync(dirname(path), { recursive: true })
            writeFileSync(path, junit(tests))
        }
        return body(dir)
    } finally {
        rmSync(dir, { recursive: true, force: true })
    }
}

// Roda a CLI com `--glob` e devolve o total de testes da linha da tabela do resumo.
function testsFor(dir, glob) {
    const out = join(dir, 'resumo.saida')
    // A CLI faz append no `--out`: apaga o anterior para a leitura ser deste glob.
    rmSync(out, { force: true })
    const run = spawnSync(process.execPath, [SCRIPT, '--title', 'T', '--glob', glob, '--out', out], { encoding: 'utf8' })
    assert.equal(run.status, 0, run.stderr)
    const row = /^\| (\d+) \| \d+ \| \d+ \| \d+ \| \d+ \|/m.exec(readFileSync(out, 'utf8'))
    assert.ok(row, 'linha da tabela ausente no resumo')
    return Number(row[1])
}

test('metacaractere no glob casa só o arquivo literal', () => withTree({ 'a+b(1).xml': 1, 'ab1.xml': 7 }, (dir) => {
    // Sem escape, `a+b(1).*` também casa `ab1.xml` (7 testes): o total sairia 8.
    assert.equal(testsFor(dir, `${dir}/a+b(1).*`), 1)
}))

test('`**/` atravessa pastas, `*` fica dentro de um segmento', () => withTree({ 'top.xml': 3, 'sub/deep/x.xml': 2, 'sub/y.txt': 9 }, (dir) => {
    assert.equal(testsFor(dir, `${dir}/**/*.xml`), 5)
    assert.equal(testsFor(dir, `${dir}/*.xml`), 3)
}))

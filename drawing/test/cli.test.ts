// The drawing half of the command draws a folder of laid-out processes into a catalogue.

import { test } from 'node:test'
import assert from 'node:assert/strict'
import { cpSync, mkdtempSync, readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { run } from '../src/cli.ts'

const examples = join(import.meta.dirname, '..', '..', 'examples')

function copy(): string {
  const folder = mkdtempSync(join(tmpdir(), 'pecking-order-'))
  for (const f of readdirSync(examples).filter((f) => f.endsWith('.svg'))) cpSync(join(examples, f), join(folder, f))
  return folder
}

test('the examples are drawn as they are', () => {
  const folder = copy()
  assert.equal(run([join(examples, 'laid-out'), folder, '--check']), 0)
})

test('a missing picture is stale, then drawn', () => {
  const folder = copy()
  writeFileSync(join(folder, 'publishing-an-article.svg'), 'old')
  assert.equal(run([join(examples, 'laid-out'), folder, '--check']), 1)
  assert.equal(run([join(examples, 'laid-out'), folder]), 0)
  assert.equal(readFileSync(join(folder, 'publishing-an-article.svg'), 'utf8'), readFileSync(join(examples, 'publishing-an-article.svg'), 'utf8'))
})

test('the colours come from the settings', () => {
  const folder = copy()
  const settings = join(folder, 'settings.json')
  writeFileSync(settings, JSON.stringify({ cornerWords: 'x', colour: { accent: '#123456' } }))
  assert.equal(run([join(examples, 'laid-out'), folder, '--settings', settings]), 0)
  assert.ok(readFileSync(join(folder, 'publishing-an-article.svg'), 'utf8').includes('#123456'))
})

test('asked wrongly', () => {
  assert.equal(run([join(examples, 'laid-out')]), 2)
  assert.equal(run([join(examples, 'laid-out'), copy(), '--colour']), 2)
})

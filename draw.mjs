#!/usr/bin/env node
// One command draws every process in a folder.
//
//   draw.mjs --dir <folder>               draw, and write what changed
//   draw.mjs --dir <folder> --check       say what is stale and stop, writing nothing
//   draw.mjs --dir <folder> --only <name> draw one process
//   draw.mjs --settings <file.json>       the catalogue's own words (settings.mjs)
//   draw.mjs --self-test                  prove the command still draws
//
// For every definition in the folder it writes the picture, the BPMN 2.0 file
// beside it, and the Steps and Reminders sections of the entry beside that, so
// a build can run --check and fail the moment a picture no longer matches the
// definition it is drawn from.

import { readdirSync, readFileSync, writeFileSync } from 'node:fs'
import { basename, join } from 'node:path'

import { readDefinition } from './definition.mjs'
import { layout } from './layout.mjs'
import { toSvg } from './svg.mjs'
import { toBpmn } from './bpmn.mjs'
import { stepsBlock, replaceSteps, remindersBlock, replaceReminders } from './steps.mjs'
import { selfTest } from './selftest.mjs'
import { settingsFrom } from './settings.mjs'

export function drawAll({ root = process.cwd(), folder = '.', check = false, only = null, settings = settingsFrom() } = {}) {
  const dir = join(root, folder)
  const shown = (file) => (folder === '.' ? file : `${folder}/${file}`)
  const names = readdirSync(dir)
    .filter((f) => f.endsWith('.json'))
    .map((f) => basename(f, '.json'))
    .filter((name) => !only || name === only)
    .sort()

  const written = []
  const stale = []
  for (const name of names) {
    const def = readDefinition(join(dir, `${name}.json`))
    const model = layout(def, settings)
    const wanted = new Map([
      [`${name}.svg`, toSvg(model)],
      [`${name}.bpmn`, toBpmn(model)],
    ])
    const entry = join(dir, `${name}.md`)
    const markdown = readSafely(entry)
    if (markdown === null) {
      const from = settings.entryTemplate ? ` Copy ${settings.entryTemplate} to ${name}.md first.` : ''
      throw new Error(`${shown(name)}.json has no entry beside it.${from}`)
    }
    const entryFile = shown(`${name}.md`)
    const withSteps = replaceSteps(markdown, stepsBlock(def, `${name}.json`), entryFile, settings.entryTemplate)
    wanted.set(`${name}.md`, replaceReminders(withSteps, remindersBlock(def, `${name}.json`), entryFile, settings.entryTemplate))

    for (const [file, contents] of wanted) {
      const path = join(dir, file)
      const current = readSafely(path)
      if (current === contents) continue
      if (check) stale.push(shown(file))
      else {
        writeFileSync(path, contents)
        written.push(shown(file))
      }
    }
  }
  return { processes: names, written, stale }
}

function readSafely(path) {
  try {
    return readFileSync(path, 'utf8')
  } catch {
    return null
  }
}

function valueOf(argv, flag) {
  const at = argv.indexOf(flag)
  return at === -1 ? null : argv[at + 1]
}

function readSettings(path) {
  try {
    return JSON.parse(readFileSync(path, 'utf8'))
  } catch (e) {
    throw new Error(`${path}: not readable as settings — ${e.message}`)
  }
}

function main(argv) {
  if (argv.includes('--self-test')) {
    const failures = selfTest()
    if (!failures.length) {
      console.log('The drawing command draws what it should.')
      return 0
    }
    console.error('The drawing command is broken:')
    for (const failure of failures) console.error(`  not true: ${failure}`)
    return 1
  }

  const check = argv.includes('--check')
  const only = valueOf(argv, '--only')
  const folder = valueOf(argv, '--dir') ?? '.'
  const settingsFile = valueOf(argv, '--settings')
  const settings = settingsFrom(settingsFile ? readSettings(settingsFile) : {})
  const { processes, written, stale } = drawAll({ folder, check, only, settings })

  if (!processes.length) {
    console.error(`No process definitions found in ${folder}.`)
    return 1
  }
  if (check) {
    if (!stale.length) {
      console.log(`Every process picture is up to date (${processes.length} ${processes.length === 1 ? 'process' : 'processes'}).`)
      return 0
    }
    console.error('These files no longer match the definition they are drawn from:')
    for (const file of stale) console.error(`  ${file}`)
    console.error('\nDraw them again and commit what is written.')
    return 1
  }
  console.log(`Drew ${processes.length} ${processes.length === 1 ? 'process' : 'processes'}.`)
  if (!written.length) console.log('Nothing changed.')
  for (const file of written) console.log(`  wrote ${file}`)
  return 0
}

if (import.meta.url === `file://${process.argv[1]}`) {
  try {
    process.exit(main(process.argv.slice(2)))
  } catch (e) {
    console.error(e.message)
    process.exit(1)
  }
}

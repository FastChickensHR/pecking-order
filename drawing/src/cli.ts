#!/usr/bin/env node
// The command for a folder of processes, the drawing half: it draws a picture
// from every laid-out process the Java half wrote, into the catalogue's folder.
//
//   pecking-order-draw <laid-out folder> <folder>             draw, and write what changed
//   pecking-order-draw <laid-out folder> <folder> --check     say which pictures are stale and fail
//   pecking-order-draw ... --settings <file>                  the catalogue's own colours

import { existsSync, readdirSync, readFileSync, realpathSync, statSync, writeFileSync } from 'node:fs'
import { basename, dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { drawFile, letteringFrom } from './node.ts'
import type { Colour } from './svg.ts'

const SETTINGS = ['cornerWords', 'entryTemplate', 'colour']

/** Runs the command; the answer is what it exits with: 0 when all is well, 1 when not, 2 when asked wrongly. */
export function run(args: string[], lettering = defaultLettering()): number {
  const folders: string[] = []
  let check = false
  let settingsFile: string | null = null
  for (let i = 0; i < args.length; i++) {
    const a = args[i]
    if (a === '--check') check = true
    else if (a === '--settings') {
      settingsFile = args[++i] ?? null
      if (settingsFile === null) return usage('--settings needs a value after it')
    } else if (a.startsWith('-')) return usage(`there is no option ${a}`)
    else folders.push(a)
  }
  if (folders.length !== 2) return usage('name the folder of laid-out processes, then the folder to draw into')
  const [laidOut, folder] = folders

  let colour: Partial<Colour> = {}
  try {
    colour = settingsFile ? coloursFrom(settingsFile) : {}
  } catch (e) {
    console.error((e as Error).message)
    return 1
  }
  if (!existsSync(laidOut) || !statSync(laidOut).isDirectory()) {
    console.error(`${laidOut} is not a folder of laid-out processes.`)
    return 1
  }
  const files = readdirSync(laidOut).filter((f) => f.endsWith('.json')).sort()
  if (!files.length) {
    console.error(`No laid-out processes found in ${laidOut}.`)
    return 1
  }
  const written: string[] = []
  const stale: string[] = []
  for (const file of files) {
    const picture = join(folder, `${basename(file, '.json')}.svg`)
    let svg: string
    try {
      svg = drawFile(join(laidOut, file), lettering, colour)
    } catch (e) {
      console.error(`${join(laidOut, file)}: ${(e as Error).message}`)
      return 1
    }
    const current = existsSync(picture) ? readFileSync(picture, 'utf8') : null
    if (current === svg) continue
    if (check) stale.push(picture)
    else {
      writeFileSync(picture, svg)
      written.push(picture)
    }
  }
  const count = `${files.length} ${files.length === 1 ? 'picture' : 'pictures'}`
  if (check) {
    if (!stale.length) {
      console.log(`Every picture is up to date (${count}).`)
      return 0
    }
    console.error('These pictures no longer match the process they are drawn from:')
    for (const p of stale) console.error(`  ${p}`)
    console.error('\nDraw them again and commit what is written.')
    return 1
  }
  console.log(`Drew ${count}.`)
  if (!written.length) console.log('No picture changed.')
  for (const p of written) console.log(`  wrote ${p}`)
  return 0
}

function usage(wrong: string): number {
  console.error(`pecking-order-draw: ${wrong}.`)
  console.error('Use: pecking-order-draw <laid-out folder> <folder> [--check] [--settings <file>]')
  return 2
}

/** The catalogue's colours from its settings file; the other settings are the Java half's. */
function coloursFrom(file: string): Partial<Colour> {
  let settings: Record<string, unknown>
  try {
    settings = JSON.parse(readFileSync(file, 'utf8'))
  } catch (e) {
    throw new Error(`${file}: not readable as settings — ${(e as Error).message}`)
  }
  const unknown = Object.keys(settings).filter((k) => !SETTINGS.includes(k))
  if (unknown.length) throw new Error(`${file}: unknown setting${unknown.length > 1 ? 's' : ''}: ${unknown.join(', ')}`)
  return (settings.colour ?? {}) as Partial<Colour>
}

/** The lettering beside the package: fonts/ in it once published, the repository's fonts/ before. */
function defaultLettering() {
  const here = dirname(fileURLToPath(import.meta.url))
  const packaged = join(here, '..', 'fonts')
  return letteringFrom(existsSync(join(packaged, 'archivo-700.woff2')) ? packaged : join(here, '..', '..', 'fonts'))
}

// npm runs the command through a link to this file, so the link is followed before comparing.
if (process.argv[1] && fileURLToPath(import.meta.url) === realpathSync(process.argv[1])) {
  process.exit(run(process.argv.slice(2)))
}

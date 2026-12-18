// Drawing from files, in Node: the lettering read from the fonts folder, and a
// laid-out process read from its file.

import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import type { LaidOut } from './laid-out.ts'
import { toSvg, type Colour, type Lettering } from './svg.ts'

/** The three faces, read from the folder holding their .woff2 files. */
export function letteringFrom(folder: string): Lettering {
  const read = (name: string) => readFileSync(join(folder, `${name}.woff2`)).toString('base64')
  return { display: read('archivo-700'), body: read('public-sans-400'), bodyStrong: read('public-sans-600') }
}

/** The picture of the laid-out process in `file`. */
export function drawFile(file: string, lettering: Lettering, colour?: Partial<Colour>): string {
  const laidOut = JSON.parse(readFileSync(file, 'utf8')) as LaidOut
  return toSvg(laidOut, { lettering, colour })
}

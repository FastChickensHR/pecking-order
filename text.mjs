// Measuring and wrapping words, with no browser.
//
// Every box in a picture is sized to the words inside it, so the command has to
// know how wide a word is before it draws anything. Each cut-down face under
// fonts/ has a companion file listing the width of every character it carries;
// those widths are the same numbers the reader's browser will use, because the
// reader's browser is given the very same face inside the picture.
//
// A character the faces do not carry is an error, not a blank box: the command
// stops and says which character, in which words.

import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { dirname, join } from 'node:path'

const here = dirname(fileURLToPath(import.meta.url))
const fontsDir = join(here, 'fonts')
const loaded = new Map()

export function loadFace(name) {
  if (!loaded.has(name)) {
    const metrics = JSON.parse(readFileSync(join(fontsDir, `${name}.json`), 'utf8'))
    loaded.set(name, metrics)
  }
  return loaded.get(name)
}

export function fontFile(name) {
  return readFileSync(join(fontsDir, `${name}.woff2`))
}

/** Width of `text` in pixels at `sizePx`, in the face named `faceName`. */
export function measure(text, faceName, sizePx, where = '') {
  const m = loadFace(faceName)
  let units = 0
  for (const ch of text) {
    const cp = ch.codePointAt(0)
    const w = m.widths[String(cp)]
    if (w === undefined) {
      throw new Error(
        `The picture cannot be drawn: the lettering does not carry "${ch}" ` +
          `(character ${cp})${where ? ` in "${where}"` : ''}. ` +
          `Either write the words with characters the faces carry, or widen the ` +
          `set in bin/process-pictures/fonts/refresh.sh and run it.`,
      )
    }
    units += w
  }
  return (units / m.unitsPerEm) * sizePx
}

/**
 * Break `text` into as few lines as fit inside `maxWidth`, never breaking a
 * word. A single word wider than the box is left on its own line and the box
 * is grown by the caller.
 */
export function wrap(text, faceName, sizePx, maxWidth) {
  const words = text.split(/\s+/).filter(Boolean)
  const lines = []
  let line = ''
  for (const word of words) {
    const next = line ? `${line} ${word}` : word
    if (line && measure(next, faceName, sizePx, text) > maxWidth) {
      lines.push(line)
      line = word
    } else {
      line = next
    }
  }
  if (line) lines.push(line)
  return lines.length ? lines : ['']
}

/** The width of the widest line. */
export function widest(lines, faceName, sizePx) {
  return lines.reduce((w, l) => Math.max(w, measure(l, faceName, sizePx)), 0)
}

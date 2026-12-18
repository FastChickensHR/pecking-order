// Every picture drawn from a laid-out process is byte for byte the example's
// picture, first drawn by the JavaScript command that came before.

import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { drawFile, letteringFrom } from '../src/node.ts'
import { toSvg, COLOUR } from '../src/svg.ts'

const root = join(import.meta.dirname, '..', '..')
const examples = join(root, 'examples')
const lettering = letteringFrom(join(root, 'fonts'))

const names = readdirSync(join(examples, 'laid-out')).filter((f) => f.endsWith('.json')).map((f) => f.slice(0, -5))

test('there are laid-out examples to draw', () => assert.ok(names.length >= 3))

for (const name of names) {
  test(`${name} is drawn as today's picture`, () => {
    const want = readFileSync(join(examples, `${name}.svg`), 'utf8')
    assert.equal(drawFile(join(examples, 'laid-out', `${name}.json`), lettering), want)
  })
}

test('a picture is drawn in the colours given', () => {
  const file = join(examples, 'laid-out', `${names[0]}.json`)
  const drawn = drawFile(file, lettering, { accent: '#123456' })
  assert.ok(drawn.includes('#123456') && !drawn.includes(COLOUR.accent))
})

test('a colour that does not exist is refused', () => {
  const laidOut = JSON.parse(readFileSync(join(examples, 'laid-out', `${names[0]}.json`), 'utf8'))
  assert.throws(() => toSvg(laidOut, { lettering, colour: { acent: '#000' } as never }), /Unknown colour: acent/)
})

test('a laid-out process of another version is refused', () => {
  const laidOut = JSON.parse(readFileSync(join(examples, 'laid-out', `${names[0]}.json`), 'utf8'))
  assert.throws(() => toSvg({ ...laidOut, version: 2 }, { lettering }), /reads version 1/)
})

// More pictures kept elsewhere: MORE_LAID_OUT names a folder of laid-out files,
// MORE_PICTURES the folder of the pictures they must come out as.
const moreLaidOut = process.env.MORE_LAID_OUT
const morePictures = process.env.MORE_PICTURES
if (moreLaidOut && morePictures) {
  for (const file of readdirSync(moreLaidOut).filter((f) => f.endsWith('.json')).sort()) {
    test(`${file} is drawn as its picture`, () => {
      const want = readFileSync(join(morePictures, file.replace(/\.json$/, '.svg')), 'utf8')
      assert.equal(drawFile(join(moreLaidOut, file), lettering), want)
    })
  }
}

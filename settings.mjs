// The few things a catalogue of processes says about itself, kept apart from
// the drawing so another catalogue can say them differently.
//
// The defaults are neutral. A catalogue that wants its own words passes a
// settings file to the command (--settings), and only what it names changes.
//
//   cornerWords      the label on the corner of a picture whose definition was
//                    written by hand rather than taken from a running system;
//                    ", as of <date>" follows when the definition gives a date
//   targetNamespace  the namespace written into every BPMN file
//   entryTemplate    where a person finds the markers an entry needs, named in
//                    the message when an entry has none; empty to name nowhere
//   colour           any of the colours in theme.mjs, by name, to draw in

import { colour } from './theme.mjs'

export const DEFAULTS = Object.freeze({
  cornerWords: 'Written by hand',
  targetNamespace: 'urn:pecking-order:processes',
  entryTemplate: '',
  colour,
})

/** The settings to draw with: the defaults, with whatever `given` names put over them. */
export function settingsFrom(given = {}) {
  const unknown = Object.keys(given).filter((k) => !(k in DEFAULTS))
  if (unknown.length) throw new Error(`Unknown setting${unknown.length > 1 ? 's' : ''}: ${unknown.join(', ')}`)
  const unknownColours = Object.keys(given.colour ?? {}).filter((k) => !(k in colour))
  if (unknownColours.length) throw new Error(`Unknown colour${unknownColours.length > 1 ? 's' : ''}: ${unknownColours.join(', ')}`)
  return { ...DEFAULTS, ...given, colour: { ...colour, ...(given.colour ?? {}) } }
}

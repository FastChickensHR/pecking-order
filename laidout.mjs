// The laid-out process: everything a picture is drawn from, as one file.
//
// The layout works out every box, circle, line and word with its exact place;
// this writes that down, with the widths of the words the picture sets beside a
// line, so whatever draws the picture needs no lettering tables of its own.
// The Java layout writes the very same file, and docs/laid-out-process.schema.json
// describes it.

import { face, size } from './theme.mjs'
import { measure, widest } from './text.mjs'
import { wordsTop } from './layout.mjs'

export const LAID_OUT_VERSION = 1

/** The laid-out process for `model`, as the object its file holds. */
export function toLaidOut(model) {
  return {
    version: LAID_OUT_VERSION,
    name: model.def.displayName,
    width: model.width,
    height: model.height,
    corner: model.corner
      ? { words: model.corner, w: measure(model.corner, face.body.file, size.corner), h: model.cornerH }
      : null,
    pool: { name: model.pool.name, x: model.pool.x, y: model.pool.y, w: model.pool.w, h: model.pool.h, titleX: model.pool.titleX },
    lanes: model.lanes.map((l) => ({ id: l.id, name: l.name, x: l.x, y: l.y, w: l.w, h: l.h })),
    phases: model.boxes.map((b) => ({ id: b.phase.id, name: b.phase.displayName, x: b.x, y: b.y, w: b.w, h: b.h })),
    nodes: model.nodes.map((s) => ({
      id: s.id,
      kind: s.kind,
      x: s.x,
      y: s.y,
      w: s.w,
      h: s.h,
      ...(s.lines ? { lines: s.lines } : {}),
      ...(s.loop ? { loop: true } : {}),
      ...(s.outcome ? { outcome: true } : {}),
    })),
    edges: model.edges.map((e) => ({
      id: e.id,
      from: e.from,
      to: e.to,
      points: e.points,
      ...(e.lines
        ? { lines: e.lines, linesW: widest(e.lines, face.body.file, size.edge), linesAt: [e.labelAt[0], wordsTop(e)] }
        : e.label
          ? { label: e.label, labelW: measure(e.label, face.body.file, size.edge), ...(e.labelAt ? { labelAt: e.labelAt } : {}) }
          : {}),
    })),
    messages: model.messages.map((m) => ({ id: m.id, from: m.from, to: m.to, points: m.points })),
    parties: model.parties.map((p) => ({ id: p.id, name: p.name, x: p.x, y: p.y, w: p.w, h: p.h })),
  }
}

/** The file's text: two-space JSON with a line break at the end. */
export function laidOutFile(model) {
  return JSON.stringify(toLaidOut(model), null, 2) + '\n'
}

// node laidout.mjs <out-folder> <definition.json>...   writes <out-folder>/<name>.json for each
if (import.meta.url === `file://${process.argv[1]}`) {
  const { writeFileSync } = await import('node:fs')
  const { basename, join } = await import('node:path')
  const { readDefinition } = await import('./definition.mjs')
  const { layout } = await import('./layout.mjs')
  const [folder, ...files] = process.argv.slice(2)
  for (const file of files) writeFileSync(join(folder, basename(file)), laidOutFile(layout(readDefinition(file))))
}

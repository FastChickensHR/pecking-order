// Drawing the picture.
//
// One file, self-contained: the cut-down brand lettering is carried inside it,
// so the picture reads the same on a machine that has never installed a font of
// ours. Nothing is fetched when the picture is opened.
//
// The output is byte-for-byte the same for the same definition, which is what
// lets the build check fail only on a real change.

import { face, size } from './theme.mjs'

// The colours of the picture being drawn, from its settings. Set at the start
// of toSvg and read by every part below; drawing is synchronous, so one
// picture never sees another's colours.
let colour
import { wordsTop } from './layout.mjs'
import { fontFile } from './text.mjs'
import { measure, widest } from './text.mjs'

export function toSvg(model) {
  const { K } = model
  colour = model.settings.colour
  const shift = model.corner ? model.cornerH : 0
  const height = model.height + shift
  const body = [
    ...model.lanes.map(lane),
    poolFrame(model.pool),
    ...model.boxes.map(phaseBox),
    ...model.edges.map(edge),
    ...model.messages.map(messageFlow),
    ...model.nodes.map(node),
    ...model.parties.map(party),
  ]
  return [
    `<svg xmlns="http://www.w3.org/2000/svg" width="${n(model.width)}" height="${n(height)}" viewBox="0 0 ${n(model.width)} ${n(height)}" role="img" aria-labelledby="picture-name">`,
    `<title id="picture-name">${esc(model.def.displayName)}</title>`,
    defs(),
    `<rect x="0" y="0" width="${n(model.width)}" height="${n(height)}" fill="${colour.canvas}"/>`,
    model.corner ? cornerLabel(model) : '',
    `<g transform="translate(0 ${n(shift)})">`,
    ...body,
    '</g>',
    '</svg>',
    '',
  ]
    .filter(Boolean)
    .join('\n')
}

// ---------------------------------------------------------------------------

function defs() {
  const faces = [face.display, face.body, face.bodyStrong]
    .map(
      (f) =>
        `@font-face{font-family:'${f.family}';font-style:normal;font-weight:${f.weight};` +
        `src:url(data:font/woff2;base64,${fontFile(f.file).toString('base64')}) format('woff2')}`,
    )
    .join('')
  const text =
    `.d{font-family:'Archivo',ui-sans-serif,system-ui,sans-serif;font-weight:700}` +
    `.b{font-family:'Public Sans',ui-sans-serif,system-ui,sans-serif;font-weight:400}` +
    `.s{font-family:'Public Sans',ui-sans-serif,system-ui,sans-serif;font-weight:600}`
  return [
    '<defs>',
    `<style>${faces}${text}</style>`,
    `<marker id="arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="8" markerHeight="8" orient="auto-start-reverse">`,
    `<path d="M0 0.5 L9 5 L0 9.5 z" fill="${colour.ink}"/>`,
    '</marker>',
    `<marker id="arrow-open" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="9" markerHeight="9" orient="auto-start-reverse">`,
    `<path d="M0.5 1 L9 5 L0.5 9" fill="${colour.canvas}" stroke="${colour.muted}" stroke-width="1.2" stroke-linejoin="round"/>`,
    '</marker>',
    `<marker id="condition" viewBox="0 0 12 12" refX="1" refY="6" markerWidth="10" markerHeight="10" orient="auto-start-reverse">`,
    `<path d="M1 6 L6 2.6 L11 6 L6 9.4 z" fill="${colour.canvas}" stroke="${colour.ink}" stroke-width="1.1"/>`,
    '</marker>',
    '</defs>',
  ].join('')
}

function poolFrame(pool) {
  const cy = pool.y + pool.h / 2
  return [
    `<rect x="${n(pool.x)}" y="${n(pool.y)}" width="${n(pool.w)}" height="${n(pool.h)}" fill="none" stroke="${colour.borderStrong}" stroke-width="1.2"/>`,
    `<rect x="${n(pool.titleX)}" y="${n(pool.y)}" width="${n(pool.x - pool.titleX)}" height="${n(pool.h)}" fill="${colour.surface2}" stroke="${colour.borderStrong}" stroke-width="1.2"/>`,
    `<text class="d" x="${n(pool.titleX + (pool.x - pool.titleX) / 2)}" y="${n(cy)}" transform="rotate(-90 ${n(pool.titleX + (pool.x - pool.titleX) / 2)} ${n(cy)})" text-anchor="middle" font-size="${size.processName}" fill="${colour.ink}">${esc(pool.name)}</text>`,
  ].join('')
}

function lane(l) {
  const cy = l.y + l.h / 2
  const headCx = l.x + 20
  return [
    `<rect x="${n(l.x)}" y="${n(l.y)}" width="${n(l.w)}" height="${n(l.h)}" fill="${colour.surface}" stroke="${colour.border}" stroke-width="1"/>`,
    `<rect x="${n(l.x)}" y="${n(l.y)}" width="40" height="${n(l.h)}" fill="${colour.canvas}" stroke="${colour.border}" stroke-width="1"/>`,
    `<text class="s" x="${n(headCx)}" y="${n(cy)}" transform="rotate(-90 ${n(headCx)} ${n(cy)})" text-anchor="middle" font-size="${size.laneName}" fill="${colour.muted}">${esc(l.name)}</text>`,
  ].join('')
}

function phaseBox(box) {
  return [
    `<rect x="${n(box.x)}" y="${n(box.y)}" width="${n(box.w)}" height="${n(box.h)}" rx="10" fill="${colour.canvas}" stroke="${colour.accent}" stroke-width="1.4"/>`,
    `<text class="d" x="${n(box.x + 14)}" y="${n(box.y + 18)}" font-size="${size.phaseName}" fill="${colour.accent}">${esc(box.phase.displayName)}</text>`,
  ].join('')
}

function node(s) {
  if (s.kind === 'start') return event(s, { stroke: colour.ink, width: 1.4 })
  // An ending nobody chose is drawn in the colour the pictures use for trouble,
  // so it is never mistaken for the ending everybody wanted; the
  // name it is reached by says which one it is.
  if (s.kind === 'end') return event(s, { stroke: s.outcome ? colour.warning : colour.ink, width: 3 })
  if (s.kind === 'timer') return timer(s)
  if (s.kind === 'clock') return waitingClock(s)
  if (s.kind === 'gateway') return gateway(s)
  const cx = s.x + s.w / 2
  const first = s.y + s.h / 2 - ((s.lines.length - 1) * 15) / 2 + size.node * 0.36
  const parts = [
    `<rect x="${n(s.x)}" y="${n(s.y)}" width="${n(s.w)}" height="${n(s.h)}" rx="8" fill="${colour.canvas}" stroke="${colour.accent}" stroke-width="1.3"/>`,
    icon(s),
    ...s.lines.map((line, i) => `<text class="b" x="${n(cx)}" y="${n(first + i * 15)}" text-anchor="middle" font-size="${size.node}" fill="${colour.ink}">${esc(line)}</text>`),
  ]
  if (s.loop) {
    parts.push(
      `<path d="${loopMark(cx, s.y + s.h - 11)}" fill="none" stroke="${colour.muted}" stroke-width="1.3" stroke-linecap="round"/>`,
    )
  }
  return parts.join('')
}

function icon(s) {
  const x = s.x + 9
  const y = s.y + 9
  if (s.kind === 'task') {
    // a person: the work is somebody's turn
    return (
      `<circle cx="${n(x + 5)}" cy="${n(y + 4)}" r="2.6" fill="none" stroke="${colour.accent}" stroke-width="1.2"/>` +
      `<path d="M${n(x)} ${n(y + 11)} a5 5 0 0 1 10 0" fill="none" stroke="${colour.accent}" stroke-width="1.2"/>`
    )
  }
  const fill = s.kind === 'send' ? colour.accent : colour.canvas
  const ink = s.kind === 'send' ? colour.canvas : colour.accent
  return (
    `<rect x="${n(x)}" y="${n(y + 1)}" width="12" height="9" rx="1.5" fill="${fill}" stroke="${colour.accent}" stroke-width="1.2"/>` +
    `<path d="M${n(x + 0.8)} ${n(y + 2)} L${n(x + 6)} ${n(y + 6.4)} L${n(x + 11.2)} ${n(y + 2)}" fill="none" stroke="${ink}" stroke-width="1.2"/>`
  )
}

function event(s, { stroke, width }) {
  const r = s.w / 2
  return `<circle cx="${n(s.x + r)}" cy="${n(s.y + r)}" r="${n(r - width / 2)}" fill="${colour.canvas}" stroke="${stroke}" stroke-width="${width}"/>`
}

function timer(s) {
  const r = s.w / 2
  const cx = s.x + r
  const cy = s.y + r
  return [
    `<circle cx="${n(cx)}" cy="${n(cy)}" r="${n(r - 0.7)}" fill="${colour.canvas}" stroke="${colour.warning}" stroke-width="1.4" stroke-dasharray="3.2 2.4"/>`,
    `<circle cx="${n(cx)}" cy="${n(cy)}" r="${n(r - 4.5)}" fill="none" stroke="${colour.warning}" stroke-width="1.4" stroke-dasharray="3.2 2.4"/>`,
    `<path d="M${n(cx)} ${n(cy - 5.5)} L${n(cx)} ${n(cy)} L${n(cx + 4)} ${n(cy + 2.4)}" fill="none" stroke="${colour.warning}" stroke-width="1.3" stroke-linecap="round"/>`,
  ].join('')
}

/**
 * Waiting for a date to arrive: the standard's own catching clock, drawn on the
 * way into the Phase it enters, with the date named beneath it because nobody
 * does this and there is no work to read it from.
 */
function waitingClock(s) {
  const r = s.w / 2
  const cx = s.x + r
  const cy = s.y + r
  const words = s.lines ?? []
  const top = s.y + s.h + 13
  return [
    `<circle cx="${n(cx)}" cy="${n(cy)}" r="${n(r - 0.7)}" fill="${colour.canvas}" stroke="${colour.ink}" stroke-width="1.3"/>`,
    `<circle cx="${n(cx)}" cy="${n(cy)}" r="${n(r - 4.5)}" fill="none" stroke="${colour.ink}" stroke-width="1.3"/>`,
    `<path d="M${n(cx)} ${n(cy - 5.5)} L${n(cx)} ${n(cy)} L${n(cx + 4)} ${n(cy + 2.4)}" fill="none" stroke="${colour.ink}" stroke-width="1.3" stroke-linecap="round"/>`,
    ...words.map(
      (line, i) =>
        `<text class="b" x="${n(cx)}" y="${n(top + i * 13)}" text-anchor="middle" font-size="${size.edge}" fill="${colour.muted}">${esc(line)}</text>`,
    ),
  ].join('')
}

function edge(e) {
  const line = `<path d="${path(e.points)}" fill="none" stroke="${colour.ink}" stroke-width="1.2" marker-end="url(#arrow)"/>`
  if (e.lines) return line + edgeLines(e)
  return e.label ? line + edgeLabel(e) : line
}

function messageFlow(m) {
  return `<path d="${path(m.points)}" fill="none" stroke="${colour.muted}" stroke-width="1.1" stroke-dasharray="6 4" marker-end="url(#arrow-open)"/>`
}

function edgeLabel(e) {
  const [ax, ay] = e.points[0]
  const [bx, by] = e.points[1] ?? e.points[0]
  const alongTop = !e.labelAt && Math.abs(by - ay) < Math.abs(bx - ax)
  const [x, y] = e.labelAt ?? [alongTop ? (ax + bx) / 2 : ax + 8, alongTop ? ay - 7 : (ay + by) / 2]
  const w = measure(e.label, face.body.file, size.edge)
  const left = alongTop ? x - w / 2 : x
  return (
    `<rect x="${n(left - 3)}" y="${n(y - size.edge)}" width="${n(w + 6)}" height="${n(size.edge + 5)}" fill="${colour.canvas}" opacity="0.92"/>` +
    `<text class="b" x="${n(x)}" y="${n(y - 2)}" text-anchor="${alongTop ? 'middle' : 'start'}" font-size="${size.edge}" fill="${colour.muted}">${esc(e.label)}</text>`
  )
}

/**
 * The words on a step between Phases: the Phase's own description of when it is
 * entered, above the arrow and clear of it.
 */
function edgeLines(e) {
  const [x] = e.labelAt
  const w = widest(e.lines, face.body.file, size.edge)
  const top = wordsTop(e)
  return (
    `<rect x="${n(x - w / 2 - 4)}" y="${n(top - 2)}" width="${n(w + 8)}" height="${n(e.lines.length * 13 + 6)}" fill="${colour.canvas}" opacity="0.92"/>` +
    e.lines
      .map((line, i) => `<text class="b" x="${n(x)}" y="${n(top + 10 + i * 13)}" text-anchor="middle" font-size="${size.edge}" fill="${colour.muted}">${esc(line)}</text>`)
      .join('')
  )
}

/** A decision: the two ways out of a Phase when its advancing action can be refused. */
function gateway(s) {
  const cx = s.x + s.w / 2
  const cy = s.y + s.h / 2
  const r = s.w / 2 - 1
  return (
    `<path d="M${n(cx - r)} ${n(cy)} L${n(cx)} ${n(cy - r)} L${n(cx + r)} ${n(cy)} L${n(cx)} ${n(cy + r)} z" fill="${colour.canvas}" stroke="${colour.ink}" stroke-width="1.4"/>` +
    `<path d="M${n(cx - 6)} ${n(cy - 6)} L${n(cx + 6)} ${n(cy + 6)} M${n(cx + 6)} ${n(cy - 6)} L${n(cx - 6)} ${n(cy + 6)}" stroke="${colour.ink}" stroke-width="1.6" stroke-linecap="round"/>`
  )
}

function party(p) {
  return [
    `<rect x="${n(p.x)}" y="${n(p.y)}" width="${n(p.w)}" height="${n(p.h)}" fill="${colour.surface2}" stroke="${colour.borderStrong}" stroke-width="1.2"/>`,
    `<text class="s" x="${n(p.x + p.w / 2)}" y="${n(p.y + p.h / 2 + 4)}" text-anchor="middle" font-size="${size.partyName}" fill="${colour.muted}">${esc(p.name)}</text>`,
  ].join('')
}

function cornerLabel(model) {
  const w = measure(model.corner, face.body.file, size.corner)
  const x = model.width - 28
  return (
    `<rect x="${n(x - w - 10)}" y="4" width="${n(w + 20)}" height="19" rx="9" fill="${colour.warningSoft}" stroke="${colour.warning}" stroke-width="1"/>` +
    `<text class="b" x="${n(x)}" y="17" text-anchor="end" font-size="${size.corner}" fill="${colour.warning}">${esc(model.corner)}</text>`
  )
}

function loopMark(cx, cy) {
  const r = 4.6
  return (
    `M${n(cx - r)} ${n(cy)} a${r} ${r} 0 1 1 ${n(r * 0.9)} ${n(r * 0.75)}` +
    ` M${n(cx - r - 2.4)} ${n(cy - 2.2)} L${n(cx - r)} ${n(cy + 1.2)} L${n(cx - r + 3.2)} ${n(cy - 1.6)}`
  )
}

function path(points) {
  return points.map(([x, y], i) => `${i ? 'L' : 'M'}${n(x)} ${n(y)}`).join(' ')
}

function n(value) {
  return String(Math.round(value * 100) / 100)
}

function esc(s) {
  return String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
}

export { widest }

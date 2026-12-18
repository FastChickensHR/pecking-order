// Drawing the picture of a laid-out process.
//
// One file, self-contained: the cut-down lettering is carried inside it, so the
// picture reads the same on a machine that has never installed a font of ours,
// and nothing is fetched when it is opened. The same laid-out process always
// gives the same bytes, which is what lets a build fail only on a real change.
//
// This is a pure function: a laid-out process and the lettering in, the
// picture out. It knows nothing of phases or rules, and runs the same in Node,
// in a browser and in a React screen.

import type { Edge, LaidOut, Message, Named, Node, Point } from './laid-out.ts'

/** The colours a picture is drawn in. */
export interface Colour {
  canvas: string
  surface: string
  surface2: string
  border: string
  borderStrong: string
  ink: string
  muted: string
  subtle: string
  accent: string
  accentSoft: string
  highlight: string
  warning: string
  warningSoft: string
}

/**
 * The default colours: coop's light palette (github.com/FastChickensHR/coop,
 * MIT). Every fill is light and every line dark, so a picture reads on white and
 * on the dark backgrounds files are often viewed against.
 */
export const COLOUR: Readonly<Colour> = Object.freeze({
  canvas: '#FFFFFF',
  surface: '#f8fafc',
  surface2: '#f1f5f9',
  border: '#e2e8f0',
  borderStrong: '#cbd5e1',
  ink: '#0f172a',
  muted: '#475569',
  subtle: '#64748b',
  accent: '#2563C9',
  accentSoft: '#E7EEFB',
  highlight: '#7C3AED',
  warning: '#a16207',
  warningSoft: '#fefce8',
})

/** The three cut-down faces carried inside every picture, each as base64 woff2. */
export interface Lettering {
  /** Archivo, weight 700: the process's and phases' names. */
  display: string
  /** Public Sans, weight 400: every other word. */
  body: string
  /** Public Sans, weight 600: the lanes' and parties' names. */
  bodyStrong: string
}

export interface Options {
  lettering: Lettering
  /** Any of the colours, by name, to draw in instead of the defaults. */
  colour?: Partial<Colour>
}

const SIZE = { processName: 15, laneName: 12, phaseName: 13, node: 12, edge: 10.5, corner: 11, partyName: 13 }

/** The picture of `laidOut`, as the text of an SVG file. */
export function toSvg(laidOut: LaidOut, options: Options): string {
  if (laidOut.version !== 1) {
    throw new Error(`This drawing reads version 1 of the laid-out process; this one is version ${laidOut.version}.`)
  }
  const unknown = Object.keys(options.colour ?? {}).filter((k) => !(k in COLOUR))
  if (unknown.length) throw new Error(`Unknown colour${unknown.length > 1 ? 's' : ''}: ${unknown.join(', ')}`)
  return new Drawing({ ...COLOUR, ...options.colour }, options.lettering).picture(laidOut)
}

class Drawing {
  private readonly colour: Colour
  private readonly lettering: Lettering

  constructor(colour: Colour, lettering: Lettering) {
    this.colour = colour
    this.lettering = lettering
  }

  picture(m: LaidOut): string {
    const shift = m.corner ? m.corner.h : 0
    const height = m.height + shift
    const body = [
      ...m.lanes.map((l) => this.lane(l)),
      this.poolFrame(m.pool),
      ...m.phases.map((p) => this.phaseBox(p)),
      ...m.edges.map((e) => this.edge(e)),
      ...m.messages.map((e) => this.messageFlow(e)),
      ...m.nodes.map((s) => this.node(s)),
      ...m.parties.map((p) => this.party(p)),
    ]
    return [
      `<svg xmlns="http://www.w3.org/2000/svg" width="${n(m.width)}" height="${n(height)}" viewBox="0 0 ${n(m.width)} ${n(height)}" role="img" aria-labelledby="picture-name">`,
      `<title id="picture-name">${esc(m.name)}</title>`,
      this.defs(),
      `<rect x="0" y="0" width="${n(m.width)}" height="${n(height)}" fill="${this.colour.canvas}"/>`,
      m.corner ? this.cornerLabel(m.width, m.corner) : '',
      `<g transform="translate(0 ${n(shift)})">`,
      ...body,
      '</g>',
      '</svg>',
      '',
    ]
      .filter(Boolean)
      .join('\n')
  }

  defs(): string {
    const c = this.colour
    const faces = [
      { family: 'Archivo', weight: 700, data: this.lettering.display },
      { family: 'Public Sans', weight: 400, data: this.lettering.body },
      { family: 'Public Sans', weight: 600, data: this.lettering.bodyStrong },
    ]
      .map(
        (f) =>
          `@font-face{font-family:'${f.family}';font-style:normal;font-weight:${f.weight};` +
          `src:url(data:font/woff2;base64,${f.data}) format('woff2')}`,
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
      `<path d="M0 0.5 L9 5 L0 9.5 z" fill="${c.ink}"/>`,
      '</marker>',
      `<marker id="arrow-open" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="9" markerHeight="9" orient="auto-start-reverse">`,
      `<path d="M0.5 1 L9 5 L0.5 9" fill="${c.canvas}" stroke="${c.muted}" stroke-width="1.2" stroke-linejoin="round"/>`,
      '</marker>',
      `<marker id="condition" viewBox="0 0 12 12" refX="1" refY="6" markerWidth="10" markerHeight="10" orient="auto-start-reverse">`,
      `<path d="M1 6 L6 2.6 L11 6 L6 9.4 z" fill="${c.canvas}" stroke="${c.ink}" stroke-width="1.1"/>`,
      '</marker>',
      '</defs>',
    ].join('')
  }

  poolFrame(pool: LaidOut['pool']): string {
    const c = this.colour
    const cy = pool.y + pool.h / 2
    const tx = pool.titleX + (pool.x - pool.titleX) / 2
    return [
      `<rect x="${n(pool.x)}" y="${n(pool.y)}" width="${n(pool.w)}" height="${n(pool.h)}" fill="none" stroke="${c.borderStrong}" stroke-width="1.2"/>`,
      `<rect x="${n(pool.titleX)}" y="${n(pool.y)}" width="${n(pool.x - pool.titleX)}" height="${n(pool.h)}" fill="${c.surface2}" stroke="${c.borderStrong}" stroke-width="1.2"/>`,
      `<text class="d" x="${n(tx)}" y="${n(cy)}" transform="rotate(-90 ${n(tx)} ${n(cy)})" text-anchor="middle" font-size="${SIZE.processName}" fill="${c.ink}">${esc(pool.name)}</text>`,
    ].join('')
  }

  lane(l: Named): string {
    const c = this.colour
    const cy = l.y + l.h / 2
    const headCx = l.x + 20
    return [
      `<rect x="${n(l.x)}" y="${n(l.y)}" width="${n(l.w)}" height="${n(l.h)}" fill="${c.surface}" stroke="${c.border}" stroke-width="1"/>`,
      `<rect x="${n(l.x)}" y="${n(l.y)}" width="40" height="${n(l.h)}" fill="${c.canvas}" stroke="${c.border}" stroke-width="1"/>`,
      `<text class="s" x="${n(headCx)}" y="${n(cy)}" transform="rotate(-90 ${n(headCx)} ${n(cy)})" text-anchor="middle" font-size="${SIZE.laneName}" fill="${c.muted}">${esc(l.name)}</text>`,
    ].join('')
  }

  phaseBox(box: Named): string {
    const c = this.colour
    return [
      `<rect x="${n(box.x)}" y="${n(box.y)}" width="${n(box.w)}" height="${n(box.h)}" rx="10" fill="${c.canvas}" stroke="${c.accent}" stroke-width="1.4"/>`,
      `<text class="d" x="${n(box.x + 14)}" y="${n(box.y + 18)}" font-size="${SIZE.phaseName}" fill="${c.accent}">${esc(box.name)}</text>`,
    ].join('')
  }

  node(s: Node): string {
    const c = this.colour
    if (s.kind === 'start') return this.event(s, c.ink, 1.4)
    // An ending nobody chose is drawn in the colour for trouble, so it is never
    // mistaken for the ending everybody wanted.
    if (s.kind === 'end') return this.event(s, s.outcome ? c.warning : c.ink, 3)
    if (s.kind === 'timer') return this.timer(s)
    if (s.kind === 'clock') return this.waitingClock(s)
    if (s.kind === 'gateway') return this.gateway(s)
    const lines = s.lines ?? []
    const cx = s.x + s.w / 2
    const first = s.y + s.h / 2 - ((lines.length - 1) * 15) / 2 + SIZE.node * 0.36
    const parts = [
      `<rect x="${n(s.x)}" y="${n(s.y)}" width="${n(s.w)}" height="${n(s.h)}" rx="8" fill="${c.canvas}" stroke="${c.accent}" stroke-width="1.3"/>`,
      this.icon(s),
      ...lines.map(
        (line, i) =>
          `<text class="b" x="${n(cx)}" y="${n(first + i * 15)}" text-anchor="middle" font-size="${SIZE.node}" fill="${c.ink}">${esc(line)}</text>`,
      ),
    ]
    if (s.loop) {
      parts.push(`<path d="${loopMark(cx, s.y + s.h - 11)}" fill="none" stroke="${c.muted}" stroke-width="1.3" stroke-linecap="round"/>`)
    }
    return parts.join('')
  }

  icon(s: Node): string {
    const c = this.colour
    const x = s.x + 9
    const y = s.y + 9
    if (s.kind === 'task') {
      // a person: the work is somebody's turn
      return (
        `<circle cx="${n(x + 5)}" cy="${n(y + 4)}" r="2.6" fill="none" stroke="${c.accent}" stroke-width="1.2"/>` +
        `<path d="M${n(x)} ${n(y + 11)} a5 5 0 0 1 10 0" fill="none" stroke="${c.accent}" stroke-width="1.2"/>`
      )
    }
    // an envelope: filled when sent, open when heard
    const fill = s.kind === 'send' ? c.accent : c.canvas
    const ink = s.kind === 'send' ? c.canvas : c.accent
    return (
      `<rect x="${n(x)}" y="${n(y + 1)}" width="12" height="9" rx="1.5" fill="${fill}" stroke="${c.accent}" stroke-width="1.2"/>` +
      `<path d="M${n(x + 0.8)} ${n(y + 2)} L${n(x + 6)} ${n(y + 6.4)} L${n(x + 11.2)} ${n(y + 2)}" fill="none" stroke="${ink}" stroke-width="1.2"/>`
    )
  }

  event(s: Node, stroke: string, width: number): string {
    const r = s.w / 2
    return `<circle cx="${n(s.x + r)}" cy="${n(s.y + r)}" r="${n(r - width / 2)}" fill="${this.colour.canvas}" stroke="${stroke}" stroke-width="${width}"/>`
  }

  /** A reminder's clock: dashed, in the colour for trouble. */
  timer(s: Node): string {
    const c = this.colour
    const r = s.w / 2
    const cx = s.x + r
    const cy = s.y + r
    return [
      `<circle cx="${n(cx)}" cy="${n(cy)}" r="${n(r - 0.7)}" fill="${c.canvas}" stroke="${c.warning}" stroke-width="1.4" stroke-dasharray="3.2 2.4"/>`,
      `<circle cx="${n(cx)}" cy="${n(cy)}" r="${n(r - 4.5)}" fill="none" stroke="${c.warning}" stroke-width="1.4" stroke-dasharray="3.2 2.4"/>`,
      `<path d="M${n(cx)} ${n(cy - 5.5)} L${n(cx)} ${n(cy)} L${n(cx + 4)} ${n(cy + 2.4)}" fill="none" stroke="${c.warning}" stroke-width="1.3" stroke-linecap="round"/>`,
    ].join('')
  }

  /** Waiting for a date to arrive, with the date named beneath, since nobody does it. */
  waitingClock(s: Node): string {
    const c = this.colour
    const r = s.w / 2
    const cx = s.x + r
    const cy = s.y + r
    const top = s.y + s.h + 13
    return [
      `<circle cx="${n(cx)}" cy="${n(cy)}" r="${n(r - 0.7)}" fill="${c.canvas}" stroke="${c.ink}" stroke-width="1.3"/>`,
      `<circle cx="${n(cx)}" cy="${n(cy)}" r="${n(r - 4.5)}" fill="none" stroke="${c.ink}" stroke-width="1.3"/>`,
      `<path d="M${n(cx)} ${n(cy - 5.5)} L${n(cx)} ${n(cy)} L${n(cx + 4)} ${n(cy + 2.4)}" fill="none" stroke="${c.ink}" stroke-width="1.3" stroke-linecap="round"/>`,
      ...(s.lines ?? []).map(
        (line, i) =>
          `<text class="b" x="${n(cx)}" y="${n(top + i * 13)}" text-anchor="middle" font-size="${SIZE.edge}" fill="${c.muted}">${esc(line)}</text>`,
      ),
    ].join('')
  }

  edge(e: Edge): string {
    const line = `<path d="${path(e.points)}" fill="none" stroke="${this.colour.ink}" stroke-width="1.2" marker-end="url(#arrow)"/>`
    if (e.lines) return line + this.edgeLines(e)
    return e.label ? line + this.edgeLabel(e) : line
  }

  messageFlow(m: Message): string {
    return `<path d="${path(m.points)}" fill="none" stroke="${this.colour.muted}" stroke-width="1.1" stroke-dasharray="6 4" marker-end="url(#arrow-open)"/>`
  }

  edgeLabel(e: Edge): string {
    const c = this.colour
    const [ax, ay] = e.points[0]
    const [bx, by] = e.points[1] ?? e.points[0]
    const alongTop = !e.labelAt && Math.abs(by - ay) < Math.abs(bx - ax)
    const [x, y] = e.labelAt ?? [alongTop ? (ax + bx) / 2 : ax + 8, alongTop ? ay - 7 : (ay + by) / 2]
    const w = e.labelW ?? 0
    const left = alongTop ? x - w / 2 : x
    return (
      `<rect x="${n(left - 3)}" y="${n(y - SIZE.edge)}" width="${n(w + 6)}" height="${n(SIZE.edge + 5)}" fill="${c.canvas}" opacity="0.92"/>` +
      `<text class="b" x="${n(x)}" y="${n(y - 2)}" text-anchor="${alongTop ? 'middle' : 'start'}" font-size="${SIZE.edge}" fill="${c.muted}">${esc(e.label ?? '')}</text>`
    )
  }

  /** The words on a step between phases, above the arrow and clear of it. */
  edgeLines(e: Edge): string {
    const c = this.colour
    const lines = e.lines ?? []
    const [x, top] = e.linesAt ?? [0, 0]
    const w = e.linesW ?? 0
    return (
      `<rect x="${n(x - w / 2 - 4)}" y="${n(top - 2)}" width="${n(w + 8)}" height="${n(lines.length * 13 + 6)}" fill="${c.canvas}" opacity="0.92"/>` +
      lines
        .map(
          (line, i) =>
            `<text class="b" x="${n(x)}" y="${n(top + 10 + i * 13)}" text-anchor="middle" font-size="${SIZE.edge}" fill="${c.muted}">${esc(line)}</text>`,
        )
        .join('')
    )
  }

  /** A decision: the two ways out of a phase whose starting step can be refused. */
  gateway(s: Node): string {
    const c = this.colour
    const cx = s.x + s.w / 2
    const cy = s.y + s.h / 2
    const r = s.w / 2 - 1
    return (
      `<path d="M${n(cx - r)} ${n(cy)} L${n(cx)} ${n(cy - r)} L${n(cx + r)} ${n(cy)} L${n(cx)} ${n(cy + r)} z" fill="${c.canvas}" stroke="${c.ink}" stroke-width="1.4"/>` +
      `<path d="M${n(cx - 6)} ${n(cy - 6)} L${n(cx + 6)} ${n(cy + 6)} M${n(cx + 6)} ${n(cy - 6)} L${n(cx - 6)} ${n(cy + 6)}" stroke="${c.ink}" stroke-width="1.6" stroke-linecap="round"/>`
    )
  }

  party(p: Named): string {
    const c = this.colour
    return [
      `<rect x="${n(p.x)}" y="${n(p.y)}" width="${n(p.w)}" height="${n(p.h)}" fill="${c.surface2}" stroke="${c.borderStrong}" stroke-width="1.2"/>`,
      `<text class="s" x="${n(p.x + p.w / 2)}" y="${n(p.y + p.h / 2 + 4)}" text-anchor="middle" font-size="${SIZE.partyName}" fill="${c.muted}">${esc(p.name)}</text>`,
    ].join('')
  }

  cornerLabel(width: number, corner: NonNullable<LaidOut['corner']>): string {
    const c = this.colour
    const w = corner.w
    const x = width - 28
    return (
      `<rect x="${n(x - w - 10)}" y="4" width="${n(w + 20)}" height="19" rx="9" fill="${c.warningSoft}" stroke="${c.warning}" stroke-width="1"/>` +
      `<text class="b" x="${n(x)}" y="17" text-anchor="end" font-size="${SIZE.corner}" fill="${c.warning}">${esc(corner.words)}</text>`
    )
  }
}

function loopMark(cx: number, cy: number): string {
  const r = 4.6
  return (
    `M${n(cx - r)} ${n(cy)} a${r} ${r} 0 1 1 ${n(r * 0.9)} ${n(r * 0.75)}` +
    ` M${n(cx - r - 2.4)} ${n(cy - 2.2)} L${n(cx - r)} ${n(cy + 1.2)} L${n(cx - r + 3.2)} ${n(cy - 1.6)}`
  )
}

function path(points: Point[]): string {
  return points.map(([x, y], i) => `${i ? 'L' : 'M'}${n(x)} ${n(y)}`).join(' ')
}

/** A number as the picture writes it: to two places, with no trailing zeros. */
function n(value: number): string {
  return String(Math.round(value * 100) / 100)
}

function esc(s: string): string {
  return String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
}

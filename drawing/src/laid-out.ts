// The laid-out process, as docs/laid-out-process.schema.json describes it:
// everything a picture is drawn from, every place in pixels from the top left.

export type Point = [number, number]

export interface Named {
  id: string
  name: string
  x: number
  y: number
  w: number
  h: number
}

export type NodeKind = 'start' | 'end' | 'task' | 'send' | 'receive' | 'timer' | 'clock' | 'gateway'

export interface Node {
  id: string
  kind: NodeKind
  x: number
  y: number
  w: number
  h: number
  /** The words, already broken into lines. */
  lines?: string[]
  /** It can be done again: drawn with the repeat mark. */
  loop?: true
  /** An ending nobody chose: drawn in the colour for trouble. */
  outcome?: true
}

export interface Edge {
  id: string
  from: string
  to: string
  points: Point[]
  /** Words set above the arrow, centred on linesAt's x, their top at linesAt's y. */
  lines?: string[]
  linesW?: number
  linesAt?: Point
  /** A short name beside the arrow; without labelAt, beside its first stretch. */
  label?: string
  labelW?: number
  labelAt?: Point
}

export interface Message {
  id: string
  from: string
  to: string
  points: Point[]
}

export interface LaidOut {
  version: 1
  name: string
  width: number
  /** Without the corner label: a picture with one is corner.h taller. */
  height: number
  corner: { words: string; w: number; h: number } | null
  pool: { name: string; x: number; y: number; w: number; h: number; titleX: number }
  lanes: Named[]
  phases: Named[]
  nodes: Node[]
  edges: Edge[]
  messages: Message[]
  parties: Named[]
}

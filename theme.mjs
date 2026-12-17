// The colours and type the pictures are drawn in.
//
// The default colours are coop's light palette (github.com/FastChickensHR/coop,
// MIT), copied by hand because the drawing command is plain Node with nothing
// to install. A catalogue draws in other colours by naming them in its
// settings (settings.mjs).
//
// Only the light values are here: a picture is one file and carries one set of
// colours. Both are readable on white and on the dark backgrounds readers view
// files against, because every fill is light and every line is dark.

export const colour = {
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
}

// Each face is one cut-down file under fonts/, carried inside every picture.
export const face = {
  display: { file: 'archivo-700', family: 'Archivo', weight: 700 },
  body: { file: 'public-sans-400', family: 'Public Sans', weight: 400 },
  bodyStrong: { file: 'public-sans-600', family: 'Public Sans', weight: 600 },
}

export const size = {
  processName: 15,
  laneName: 12,
  phaseName: 13,
  node: 12,
  edge: 10.5,
  corner: 11,
  partyName: 13,
}

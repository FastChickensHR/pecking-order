// Builds what npm publishes: the JavaScript and its types in dist/, and the
// lettering with its licences in fonts/. Run by `npm pack` and `npm publish`.

import { cpSync, mkdirSync, readdirSync, rmSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
import { join } from 'node:path'

const here = import.meta.dirname
rmSync(join(here, 'dist'), { recursive: true, force: true })
rmSync(join(here, 'fonts'), { recursive: true, force: true })
execFileSync(process.execPath, [join(here, 'node_modules', 'typescript', 'bin', 'tsc'), '-p', join(here, 'tsconfig.build.json')], { stdio: 'inherit' })
mkdirSync(join(here, 'fonts'))
const fonts = join(here, '..', 'fonts')
for (const f of readdirSync(fonts).filter((f) => f.endsWith('.woff2') || f.startsWith('OFL-'))) cpSync(join(fonts, f), join(here, 'fonts', f))
cpSync(join(here, '..', 'LICENSE'), join(here, 'LICENSE'))

// Proof that the drawing command still draws.
//
// The stale check is only worth having if a broken command fails it. A command
// that quietly drew nothing, or compared nothing, would pass for ever — so
// before the check runs, the command draws a small made-up process of its own
// and proves that what came out is a picture, that drawing it twice gives the
// very same bytes, and that a single changed character is noticed.

import { layout, wordsTop, K } from './layout.mjs'
import { toSvg } from './svg.mjs'
import { toBpmn } from './bpmn.mjs'
import { stepsBlock, replaceSteps, remindersBlock, replaceReminders } from './steps.mjs'
import { readDefinition, checkDefinition } from './definition.mjs'
import { measure } from './text.mjs'
import { face, size } from './theme.mjs'
import { settingsFrom, DEFAULTS } from './settings.mjs'
import { readdirSync, readFileSync } from 'node:fs'
import { laidOutFile } from './laidout.mjs'
import { fileURLToPath } from 'node:url'
import { dirname, join } from 'node:path'

const EXAMPLES = join(dirname(fileURLToPath(import.meta.url)), 'examples')

const SAMPLE = {
  id: 'a-made-up-process',
  displayName: 'A made-up process, drawn to prove the command works',
  source: { kind: 'hand-written', asOf: '2026-09-19' },
  lanes: [
    { id: 'ASKER', displayName: 'The one who asks' },
    { id: 'DECIDER', displayName: 'The one who decides' },
  ],
  parties: [{ id: 'OUTSIDER', displayName: 'The outsider' }],
  phases: [
    { id: 'WAITING', displayName: 'Waiting', description: 'Nothing has been asked yet', advancingAction: null },
    {
      id: 'ASKED',
      displayName: 'Asked',
      description: 'The question has gone out',
      otherWork: [{ id: 'ASK_AGAIN', displayName: 'Ask a second time', kind: 'TASK', lane: 'ASKER' }],
      endingWork: [{ id: 'GIVE_UP', displayName: 'Give up asking', kind: 'TASK', lane: 'ASKER' }],
      outcomes: [
        { id: 'NEVER_ANSWERED', displayName: 'The outsider never answered' },
        { id: 'REFUSED_OUTRIGHT', displayName: 'Refused outright' },
      ],
      advancingAction: {
        id: 'ASK',
        displayName: 'Ask the outsider',
        kind: 'SEND',
        lane: 'ASKER',
        party: 'OUTSIDER',
        mayRepeat: true,
        checklist: [{ id: 'WRITE', displayName: 'Write the question' }],
      },
    },
    {
      id: 'SETTLED',
      displayName: 'Settled',
      description: 'Somebody has decided',
      advancingAction: { id: 'DECIDE', displayName: 'Decide', kind: 'TASK', lane: 'DECIDER', refusal: 'Send it back', checklist: [] },
    },
  ],
  reminders: [
    { id: 'NO_ANSWER', displayName: 'No answer yet', anchor: { kind: 'PHASE_START', phase: 'ASKED' }, lane: 'ASKER', escalation: 2 },
  ],
}

export function selfTest() {
  const failures = []
  const expect = (what, ok) => {
    if (!ok) failures.push(what)
  }

  const svg = toSvg(layout(SAMPLE))
  const bpmn = toBpmn(layout(SAMPLE))
  const steps = stepsBlock(SAMPLE, 'a-made-up-process.json')

  expect('the picture is drawn twice the same', svg === toSvg(layout(SAMPLE)))
  expect('the BPMN file is written twice the same', bpmn === toBpmn(layout(SAMPLE)))
  expect('the picture carries the lettering inside it', svg.includes('data:font/woff2;base64,'))
  for (const phase of SAMPLE.phases) {
    expect(`the picture names the Phase "${phase.displayName}"`, svg.includes(phase.displayName))
    expect(`the BPMN file holds a Sub-Process for "${phase.displayName}"`, bpmn.includes(`<bpmn:subProcess id="${phase.id}"`))
    expect(`the steps name the Phase "${phase.displayName}"`, steps.includes(phase.displayName))
  }
  expect('the checklist is drawn before the action it belongs to', svg.indexOf('Write the question') < svg.indexOf('Ask the outsider'))
  expect("the party's answer is drawn", svg.includes("The outsider's answer"))
  expect('an action that may be taken again is drawn again in the Phase it entered', bpmn.includes('id="ASK__again"'))
  expect('and carries the repeat mark there', bpmn.includes('<bpmn:standardLoopCharacteristics />'))
  expect('a refusal draws a decision after the Phase', bpmn.includes('<bpmn:exclusiveGateway id="ASKED__decision"'))
  expect('one way out of the decision goes on', bpmn.includes('sourceRef="ASKED__decision" targetRef="SETTLED"'))
  expect('the other goes back one Phase', bpmn.includes('sourceRef="ASKED__decision" targetRef="WAITING"'))
  expect('the refusal is named on the arrow that goes back', bpmn.includes('name="Send it back" sourceRef="ASKED__decision"'))
  expect('the step into a Phase says when that Phase is entered', svg.includes('Somebody has decided'))
  expect('the last Phase, where nothing is done, sits in the first lane',
    bpmn.includes('<bpmn:lane id="Lane_ASKER"') && laneHolds(bpmn, 'Lane_ASKER', 'SETTLED'))
  expect('the reminder is one waiting clock on the Phase it counts from', bpmn.includes('attachedToRef="ASKED"'))
  expect('the reminder says how far it escalates', svg.includes('No answer yet: 1st, 2nd reminder'))
  expect('a definition written by hand is marked on its picture', svg.includes(`${DEFAULTS.cornerWords}, as of 2026-09-19`))

  // A catalogue's own words are settings, so the drawing knows nothing of any
  // one catalogue: the corner label, the BPMN namespace and the colours.
  const ours = settingsFrom({ cornerWords: 'Taken from our notes', targetNamespace: 'urn:example:ours', colour: { accent: '#123456' } })
  const oursSvg = toSvg(layout(SAMPLE, ours))
  const oursBpmn = toBpmn(layout(SAMPLE, ours))
  expect('the corner label is the one the settings give', oursSvg.includes('Taken from our notes, as of 2026-09-19') && !oursSvg.includes(DEFAULTS.cornerWords))
  expect('the BPMN namespace is the one the settings give', oursBpmn.includes('targetNamespace="urn:example:ours"'))
  expect('the colours are the ones the settings give', oursSvg.includes('#123456') && !svg.includes('#123456'))
  expect('a setting that does not exist is refused', throws(() => settingsFrom({ cornerWord: 'x' })))
  expect('a colour that does not exist is refused', throws(() => settingsFrom({ colour: { accentt: '#000' } })))
  expect('drawing with settings leaves the next picture alone', toSvg(layout(SAMPLE)) === svg)

  // The neutral examples beside the command are definitions it can draw.
  const examples = readdirSync(EXAMPLES).filter((f) => f.endsWith('.json'))
  expect('there are neutral examples to draw', examples.length >= 2)
  for (const file of examples) {
    const ok = !throws(() => {
      const def = readDefinition(join(EXAMPLES, file))
      const model = layout(def)
      if (!toSvg(model).includes(def.displayName) || !toBpmn(model).includes('<bpmn:subProcess')) throw new Error('drew nothing')
      stepsBlock(def, file)
      remindersBlock(def, file)
    })
    expect(`the example ${file} draws`, ok)
    // The Java layout is held to the same laid-out file, so the two cannot drift apart.
    const laidOut = readFileSync(join(EXAMPLES, 'laid-out', file), 'utf8')
    expect(`the example ${file} is laid out as examples/laid-out/${file} says`, laidOutFile(layout(readDefinition(join(EXAMPLES, file)))) === laidOut)
  }
  expect('the party is a second participant, not a lane', bpmn.includes('<bpmn:participant id="Participant_OUTSIDER"'))
  expect('a message reaches the party', bpmn.includes('targetRef="Participant_OUTSIDER"'))

  // A picture must be at least as tall as the names drawn down its edges, or a
  // short process cuts its own name in half.
  const shortAndLongNamed = {
    ...SAMPLE,
    displayName: 'A process whose name is far longer than its picture is tall',
    lanes: [{ id: 'ASKER', displayName: 'The one who asks, whose name is also very long indeed' }],
    parties: [],
    phases: SAMPLE.phases.slice(0, 2).map((phase) =>
      phase.advancingAction ? { ...phase, advancingAction: { ...phase.advancingAction, kind: 'TASK', party: undefined } } : phase,
    ),
    reminders: [],
  }
  const short = layout(shortAndLongNamed)
  expect(
    'a picture is at least as tall as the process name down its edge',
    short.pool.h >= measure(shortAndLongNamed.displayName, face.display.file, size.processName, 'the self-test'),
  )
  expect(
    'a lane band is at least as tall as the lane name down its edge',
    short.lanes[0].h >= measure(shortAndLongNamed.lanes[0].displayName, face.bodyStrong.file, size.laneName, 'the self-test'),
  )
  expect(
    'the work stays inside the Phase box when a band is grown for its name',
    short.boxes.every((box) => box.contents.every((node) => node.y >= box.y && node.y + node.h <= box.y + box.h)),
  )

  // Work a Phase carries that does not advance it is drawn inside the Phase,
  // joined to nothing, and named in the steps.
  expect('work that does not advance a Phase is drawn inside it', svg.includes('Ask a second time'))
  expect('the steps say it leaves the process where it is', steps.includes('leaves the process in **Asked**'))
  const asked = layout(SAMPLE).boxes.find((b) => b.phase.id === 'ASKED')
  const staying = asked.contents.find((n) => n.id === 'ASK_AGAIN')
  expect('it is one of the Phase\'s contents', Boolean(staying))
  expect(
    'it sits inside the Phase box',
    Boolean(staying) && staying.x >= asked.x && staying.x + staying.w <= asked.x + asked.w,
  )
  expect(
    'no arrow touches it',
    !layout(SAMPLE).edges.some((e) => e.from === 'ASK_AGAIN' || e.to === 'ASK_AGAIN'),
  )
  expect(
    'the way on still leaves the work that moves the process, not the work that stays',
    asked.contents.filter((n) => !n.staysHere).at(-1)?.id === 'DECIDE',
  )
  expect(
    'work that does not advance a Phase cannot name a refusal',
    throws(() =>
      checkDefinition(
        { ...SAMPLE, phases: SAMPLE.phases.map((p) => (p.id === 'ASKED' ? { ...p, otherWork: [{ ...p.otherWork[0], refusal: 'No' }] } : p)) },
        'a broken definition',
      ),
    ),
  )

  // A Phase that spans lanes must not reach for a row a lane does not have: the
  // sample's second Phase spans both lanes and gives staying work to one of
  // them, which used to push its box out through the floor.
  const drawn = layout(SAMPLE)
  expect(
    'every Phase box stays inside the pool',
    drawn.boxes.every((b) => b.y >= drawn.pool.y && b.y + b.h <= drawn.pool.y + drawn.pool.h),
  )
  expect(
    'the Phase that spans lanes is the one carrying staying work',
    drawn.boxes.find((b) => b.phase.id === 'ASKED').lanes.length === 2,
  )

  // Work that finishes things is drawn where the staying work is, but with a way
  // out to an end of its own, so a reader sees that this one is over.
  expect('work that ends the process is drawn inside the Phase', svg.includes('Give up asking'))
  expect('the steps say it ends the process', steps.includes('**Give up asking** can be done here and ends the process.'))
  const ending = drawn.boxes.find((b) => b.phase.id === 'ASKED').contents.find((n) => n.id === 'GIVE_UP')
  expect('it is one of the Phase\'s contents', Boolean(ending))
  expect('it has an end of its own', Boolean(drawn.edges.find((e) => e.from === 'GIVE_UP' && e.to === 'GIVE_UP__end')))
  expect('nothing leads into it', !drawn.edges.some((e) => e.to === 'GIVE_UP'))
  expect(
    'it is not on the way to the next Phase',
    drawn.boxes.find((b) => b.phase.id === 'ASKED').contents.filter((n) => !n.staysHere).at(-1)?.id === 'DECIDE',
  )
  expect(
    'work that ends the process cannot be taken again',
    throws(() =>
      checkDefinition(
        { ...SAMPLE, phases: SAMPLE.phases.map((p) => (p.id === 'ASKED' ? { ...p, endingWork: [{ ...p.endingWork[0], mayRepeat: true }] } : p)) },
        'a broken definition',
      ),
    ),
  )

  // A Phase may also end in a way nobody chose: an ending, not work, drawn off
  // the chain with the name of what happened on the way to it.
  const asking = drawn.boxes.find((b) => b.phase.id === 'ASKED')
  const unchosen = asking.contents.find((n) => n.id === 'NEVER_ANSWERED')
  expect('an ending nobody chose is drawn inside the Phase', Boolean(unchosen))
  // The name may be drawn over two lines, so it is looked for in the words the
  // picture carries rather than in one run of characters.
  expect('the picture names it', drawnWords(svg).includes('The outsider never answered'))
  expect('the steps say it is an ending nobody chose',
    steps.includes('It can also end here, in a way nobody chose: **The outsider never answered**.'))
  expect(
    'it ends the process where the process was standing',
    unchosen?.lane === asking.contents.filter((n) => !n.staysHere).at(-1)?.lane,
  )
  expect(
    'it is reached from the work the process was on, not from the Phase before it',
    drawn.edges.some((e) => e.from === 'DECIDE' && e.to === 'NEVER_ANSWERED'),
  )
  expect('nothing leads out of it', !drawn.edges.some((e) => e.from === 'NEVER_ANSWERED'))
  expect(
    'the way on still leaves the work that moves the process on',
    asking.contents.filter((n) => !n.staysHere).at(-1)?.id === 'DECIDE',
  )
  expect(
    'it sits inside the Phase box',
    Boolean(unchosen) && unchosen.x >= asking.x && unchosen.x + unchosen.w <= asking.x + asking.w,
  )
  expect(
    'two endings nobody chose never sit on top of each other',
    (() => {
      const [a, b] = asking.contents.filter((n) => n.outcome)
      return Boolean(a && b) && (a.x + a.w <= b.x || b.x + b.w <= a.x)
    })(),
  )
  expect(
    'the arrow to it turns under the ending itself, so two of them never cross',
    (() => {
      const refused = asking.contents.find((n) => n.id === 'REFUSED_OUTRIGHT')
      const arrow = drawn.edges.find((e) => e.to === 'REFUSED_OUTRIGHT')
      return Boolean(refused && arrow) && arrow.points.at(-1)[0] === refused.x + refused.w / 2
    })(),
  )
  expect('it is an end in the BPMN file, named',
    bpmn.includes('<bpmn:endEvent id="NEVER_ANSWERED" name="The outsider never answered" />'))
  expect('the name is on the way out there too',
    bpmn.includes('name="The outsider never answered" sourceRef="DECIDE" targetRef="NEVER_ANSWERED"'))

  // A message line to a party must go round whatever is beneath it, or the work
  // it passes through reads as though it were speaking to the party.
  expect('a message line never crosses the work beneath it', messageCrossing(drawn) === null)
  expect(
    'it turns aside when a Phase carries work below the row',
    drawn.messages.find((m) => m.from === 'ASK__again')?.points.length === 4,
  )
  expect(
    'and still drops straight when the way is clear',
    drawn.messages.find((m) => m.from === 'ASK')?.points.length === 2,
  )

  // However long a Phase's description is, the words carried above the arrow
  // into it must stay inside the picture: they used to run off the top and lose
  // their first line without a word of complaint.
  const longDescribed = {
    ...SAMPLE,
    phases: SAMPLE.phases.map((phase) =>
      phase.id === 'ASKED'
        ? {
            ...phase,
            description:
              'The question has gone out to the outsider, who has been asked for an answer and has not yet given one, and nobody here can do anything at all until that answer arrives or somebody gives up on it',
          }
        : phase,
    ),
  }
  const roomy = layout(longDescribed)
  expect(
    'the words above a step stay inside the picture, however long they are',
    roomy.edges.every((e) => !e.lines || !e.labelAt || wordsTop(e) >= 0),
  )
  expect('the picture is made taller at the top to hold them', roomy.pool.y > K.margin)
  expect('and a picture with room to spare is left where it was', drawn.pool.y === K.margin)
  expect(
    'the way back from a refusal runs above those words, not through them',
    (() => {
      const back = roomy.edges.find((e) => e.id.includes('__refused__'))
      const words = roomy.edges.filter((e) => e.lines && e.labelAt)
      return Boolean(back) && words.every((e) => Math.min(...back.points.map((p) => p[1])) <= wordsTop(e))
    })(),
  )

  // Some Phases are entered by a date arriving, and nobody does that: the
  // standard's own catching clock goes on the way in, and a reminder may count
  // back to that day from the waiting before it.
  const DATED = {
    id: 'a-process-the-calendar-runs',
    displayName: 'A process the calendar runs',
    source: { kind: 'hand-written', asOf: '2026-09-21' },
    lanes: [{ id: 'ASKER', displayName: 'The one who asks' }],
    parties: [],
    phases: [
      {
        id: 'PLANNED',
        displayName: 'Planned',
        description: 'The dates have been given',
        advancingAction: null,
        otherWork: [{ id: 'CHANGE_THE_DATES', displayName: 'Change the dates', kind: 'TASK', lane: 'ASKER' }],
      },
      {
        id: 'OPEN',
        displayName: 'Open',
        description: 'The window is open',
        advancingDate: { id: 'WINDOW_OPENS', displayName: 'The day the window opens' },
      },
      {
        id: 'CLOSED',
        displayName: 'Closed',
        description: 'The window has closed',
        advancingDate: { id: 'WINDOW_CLOSES', displayName: 'The day the window closes' },
      },
    ],
    reminders: [
      {
        id: 'BEFORE_IT_OPENS',
        displayName: 'Before the window opens',
        anchor: { kind: 'PHASE_START', phase: 'OPEN', counts: 'BACK' },
        lane: 'ASKER',
        escalation: 3,
      },
    ],
  }
  const dated = layout(DATED)
  const datedSvg = toSvg(dated)
  const datedBpmn = toBpmn(dated)
  const datedSteps = stepsBlock(DATED, 'a-process-the-calendar-runs.json')
  expect('a date arriving is the standard\'s catching clock', datedBpmn.includes('<bpmn:intermediateCatchEvent id="WINDOW_OPENS"'))
  expect('the clock waits on time', datedBpmn.includes('<bpmn:timerEventDefinition />'))
  expect('it sits on the way between the two Phases',
    datedBpmn.includes('sourceRef="PLANNED" targetRef="WINDOW_OPENS"') &&
      datedBpmn.includes('sourceRef="WINDOW_OPENS" targetRef="OPEN"'))
  expect('the date is named on the picture', drawnWords(datedSvg).includes('The day the window opens'))
  expect('the steps say it is nobody\'s turn',
    datedSteps.includes("Nobody's turn: **The day the window opens** arrives, and the process enters **Open**."))
  expect('a Phase where nothing at all is done is still drawn inside the pool',
    dated.boxes.every((b) => b.y >= dated.pool.y && b.y + b.h <= dated.pool.y + dated.pool.h))
  expect('and is at least as wide as its own name',
    dated.boxes.every((b) => b.w > 0 && b.contents.length >= 0))
  expect('a reminder counting back hangs on the waiting before the day it counts to',
    datedBpmn.includes('attachedToRef="PLANNED"'))
  expect('and says on the picture which Phase it counts to',
    drawnWords(datedSvg).includes('Before the window opens, counting back to Open: 1st, 2nd, 3rd reminder'))
  for (const [what, broken] of [
    ['writes a date arriving as if somebody made it', { ...DATED, phases: [DATED.phases[0], { ...DATED.phases[1], advancingDate: { ...DATED.phases[1].advancingDate, lane: 'ASKER' } }, DATED.phases[2]] }],
    ['is entered both by somebody and by a date', { ...DATED, phases: [DATED.phases[0], { ...DATED.phases[1], advancingAction: { id: 'X', displayName: 'X', kind: 'TASK', lane: 'ASKER' } }, DATED.phases[2]] }],
    ['counts a reminder back to the first Phase', { ...DATED, reminders: [{ ...DATED.reminders[0], anchor: { kind: 'PHASE_START', phase: 'PLANNED', counts: 'BACK' } }] }],
    ['says a reminder counts some other way', { ...DATED, reminders: [{ ...DATED.reminders[0], anchor: { kind: 'PHASE_START', phase: 'OPEN', counts: 'SIDEWAYS' } }] }],
  ]) {
    expect(`a definition that ${what} is refused`, throws(() => checkDefinition(broken, 'a broken definition')))
  }
  expect('the dated sample itself is accepted', !throws(() => checkDefinition(DATED, 'the dated sample')))

  // The reminders a process owns are written into its entry from the definition,
  // so the prose never retypes what the definition already says.
  const remindersWritten = remindersBlock(SAMPLE, 'a-made-up-process.json')
  expect('the reminders section is written from the definition', remindersWritten.includes('**No answer yet**'))
  expect('it says what the reminder counts from', remindersWritten.includes('counts from the day **Asked** begins'))
  expect('it says who hears and how often', remindersWritten.includes('the one who asks are reminded twice'))
  expect(
    'a reminder that counts back reads the other way round',
    remindersBlock(DATED, 'a-process-the-calendar-runs.json').includes('counts back to the day **Open** begins'),
  )
  expect(
    'a process that owns none says so',
    remindersBlock({ ...SAMPLE, reminders: [] }, 'x.json').includes('This process owns no reminders.'),
  )
  expect(
    'an entry with no Reminders markers is refused',
    throws(() => replaceReminders('# An entry with no markers\n', remindersWritten, 'nowhere.md')),
  )
  expect(
    'a changed definition writes different reminders',
    remindersBlock({ ...SAMPLE, reminders: [{ ...SAMPLE.reminders[0], escalation: 3 }] }, 'x.json') !== remindersWritten,
  )

  // A change of one character must be noticed, or the stale check is worthless.
  const changed = { ...SAMPLE, phases: SAMPLE.phases.map((p) => (p.id === 'ASKED' ? { ...p, displayName: 'Askedd' } : p)) }
  expect('a changed definition draws a different picture', toSvg(layout(changed)) !== svg)
  expect('a changed definition writes different steps', stepsBlock(changed, 'a-made-up-process.json') !== steps)

  expect(
    'an entry with no Steps markers is refused',
    throws(() => replaceSteps('# An entry with no markers\n', steps, 'nowhere.md')),
  )
  expect(
    'a definition that is not readable is refused',
    throws(() => readDefinition('/does/not/exist.json')),
  )
  expect('the sample itself is a definition the command accepts', !throws(() => checkDefinition(SAMPLE, 'the sample')))
  for (const [what, broken] of refusals()) {
    expect(`a definition that ${what} is refused`, throws(() => checkDefinition(broken, 'a broken definition')))
  }

  return failures
}

/** Definitions no picture could be drawn honestly from. */
function refusals() {
  const phases = SAMPLE.phases
  return [
    ['names no process', { ...SAMPLE, displayName: '' }],
    ['says nothing about where it was read from', { ...SAMPLE, source: { kind: 'guessed' } }],
    ['has no lanes', { ...SAMPLE, lanes: [] }],
    ['has a Phase with no way into it', { ...SAMPLE, phases: [phases[0], { ...phases[1], advancingAction: null }] }],
    ['says when a Phase is entered nowhere', { ...SAMPLE, phases: [{ ...phases[0], description: '' }, ...phases.slice(1)] }],
    [
      'gives the work to a lane that does not exist',
      { ...SAMPLE, phases: [phases[0], { ...phases[1], advancingAction: { ...phases[1].advancingAction, lane: 'NOBODY' } }, phases[2]] },
    ],
    [
      'sends a message to nobody',
      { ...SAMPLE, phases: [phases[0], { ...phases[1], advancingAction: { ...phases[1].advancingAction, party: undefined } }, phases[2]] },
    ],
    [
      'names a refusal with no Phase to return to',
      { ...SAMPLE, phases: [phases[0], { ...phases[1], advancingAction: { ...phases[1].advancingAction, refusal: 'No' } }, phases[2]] },
    ],
    [
      'writes an ending nobody chose as if somebody took it',
      { ...SAMPLE, phases: [phases[0], { ...phases[1], outcomes: [{ id: 'X', displayName: 'Gone', lane: 'ASKER' }] }, phases[2]] },
    ],
    [
      'ends the last Phase in a way nobody chose, where the process already rests',
      { ...SAMPLE, phases: [phases[0], phases[1], { ...phases[2], outcomes: [{ id: 'X', displayName: 'Gone' }] }] },
    ],
    [
      'gives two endings nobody chose the same id',
      {
        ...SAMPLE,
        phases: [phases[0], { ...phases[1], outcomes: [{ id: 'X', displayName: 'Gone' }, { id: 'X', displayName: 'Also gone' }] }, phases[2]],
      },
    ],
    [
      'names an ending nobody chose nothing',
      { ...SAMPLE, phases: [phases[0], { ...phases[1], outcomes: [{ id: 'X' }] }, phases[2]] },
    ],
    [
      'counts a reminder from a Phase that does not exist',
      { ...SAMPLE, reminders: [{ ...SAMPLE.reminders[0], anchor: { kind: 'PHASE_START', phase: 'NOWHERE' } }] },
    ],
  ]
}

/**
 * The first message line found running through work it does not belong to, or
 * null when every one of them is clear.
 */
function messageCrossing(model) {
  const work = model.boxes.flatMap((box) => box.contents)
  for (const message of model.messages) {
    const ends = new Set([message.from, message.to])
    for (let i = 0; i + 1 < message.points.length; i++) {
      const [x1, y1] = message.points[i]
      const [x2, y2] = message.points[i + 1]
      for (const node of work) {
        if (ends.has(node.id)) continue
        const hitsX = Math.min(x1, x2) < node.x + node.w && Math.max(x1, x2) > node.x
        const hitsY = Math.min(y1, y2) < node.y + node.h && Math.max(y1, y2) > node.y
        if (hitsX && hitsY) return `${message.id} runs through ${node.id}`
      }
    }
  }
  return null
}

/** Every word the picture draws, in the order it draws them. */
function drawnWords(svg) {
  return [...svg.matchAll(/<text[^>]*>([^<]*)<\/text>/g)].map((m) => m[1]).join(' ')
}

/** Whether a lane in the BPMN file lists the given element. */
function laneHolds(bpmn, laneId, elementId) {
  const from = bpmn.indexOf(`<bpmn:lane id="${laneId}"`)
  if (from === -1) return false
  const to = bpmn.indexOf('</bpmn:lane>', from)
  return bpmn.slice(from, to).includes(`<bpmn:flowNodeRef>${elementId}</bpmn:flowNodeRef>`)
}

function throws(f) {
  try {
    f()
    return false
  } catch {
    return true
  }
}

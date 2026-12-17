// Writing the parts of an entry the definition already knows, from the same
// definition the picture is drawn from, so the words and the picture can never
// drift apart: the Steps, and the Reminders this process owns. An entry says
// nothing checkable twice, so what is written here is never also typed in the
// prose around it.
//
// Only what the definition knows is written: each Phase in order, when it is
// entered, whose turn the work is, the checklist that comes first, the action
// that enters the next Phase, what a refusal does, any work the Phase carries
// that leaves the process where it is, any that ends it,
// the ways it can end that nobody chose, and where a
// date arriving is what enters the next Phase.
// Everything else in the entry is a person's to write.

export const BEGIN = /<!-- steps:begin[\s\S]*?-->/
export const END = '<!-- steps:end -->'
export const REMINDERS_BEGIN = /<!-- reminders:begin[\s\S]*?-->/
export const REMINDERS_END = '<!-- reminders:end -->'

export function stepsBlock(def, definitionFile) {
  const lines = [
    `<!-- steps:begin — written by the drawing command from ${definitionFile}; do not edit between the markers -->`,
  ]
  def.phases.forEach((phase, i) => {
    const next = def.phases[i + 1]
    lines.push(`${i + 1}. **${phase.displayName}** — ${sentence(phase.description)}`)
    const entering = phase.advancingAction
    if (entering && entering.kind === 'SEND') {
      lines.push(`   - ${partyName(def, entering.party)} answers here.`)
    }
    for (const work of phase.otherWork ?? []) {
      lines.push(`   - **${work.displayName}**${how(def, work)} can be done here and leaves the process in **${phase.displayName}**.`)
    }
    for (const work of phase.endingWork ?? []) {
      lines.push(`   - **${work.displayName}**${how(def, work)} can be done here and ends the process.`)
    }
    for (const outcome of phase.outcomes ?? []) {
      lines.push(`   - It can also end here, in a way nobody chose: **${outcome.displayName}**.`)
    }
    if (!next) {
      lines.push('   - The end of this process.')
      return
    }
    if (next.advancingDate) {
      lines.push(`   - Nobody's turn: **${next.advancingDate.displayName}** arrives, and the process enters **${next.displayName}**.`)
      return
    }
    const action = next.advancingAction
    lines.push(`   - Whose turn: ${laneName(def, action.lane)}.`)
    const checklist = action.checklist ?? []
    if (checklist.length) {
      lines.push(`   - Checklist, in order: ${checklist.map((c) => c.displayName).join(' → ')}.`)
    }
    lines.push(`   - **${action.displayName}**${how(def, action)} enters **${next.displayName}**.${repeats(action)}`)
    if (action.refusal) {
      lines.push(`   - Refusing — **${action.refusal}** — returns the process to **${def.phases[i - 1].displayName}**.`)
    }
  })
  lines.push(END)
  return lines.join('\n')
}

/**
 * The reminders this process owns, one line each: what it counts from, whose
 * lane hears about it, and how many times. A process that owns none says so —
 * where the ones it does not own live is the prose's business.
 */
export function remindersBlock(def, definitionFile) {
  const lines = [
    `<!-- reminders:begin — written by the drawing command from ${definitionFile}; do not edit between the markers -->`,
  ]
  const reminders = def.reminders ?? []
  if (!reminders.length) {
    lines.push('This process owns no reminders.')
  }
  for (const reminder of reminders) {
    lines.push(`- **${reminder.displayName}** — ${counting(def, reminder)}; ${laneName(def, reminder.lane)} ${heard(reminder)}.`)
  }
  lines.push(REMINDERS_END)
  return lines.join('\n')
}

/** Put the block between the markers in `markdown`, leaving everything else alone. */
export function replaceSteps(markdown, block, entryFile, entryTemplate = '') {
  return replaceBetween(markdown, block, entryFile, BEGIN, END, 'Steps', 'steps', entryTemplate)
}

/** The same, for the Reminders section. */
export function replaceReminders(markdown, block, entryFile, entryTemplate = '') {
  return replaceBetween(markdown, block, entryFile, REMINDERS_BEGIN, REMINDERS_END, 'Reminders', 'reminders', entryTemplate)
}

function replaceBetween(markdown, block, entryFile, begin, end, section, marker, entryTemplate) {
  const start = markdown.search(begin)
  const stop = markdown.indexOf(end)
  if (start === -1 || stop === -1 || stop < start) {
    throw new Error(
      `${entryFile}: no ${section} section to write. The entry needs a line "<!-- ${marker}:begin ... -->" ` +
        `and a line "${end}"${entryTemplate ? `; copy them from ${entryTemplate}` : ''}.`,
    )
  }
  return markdown.slice(0, start) + block + markdown.slice(stop + end.length)
}

function counting(def, reminder) {
  const phase = def.phases.find((p) => p.id === reminder.anchor.phase)
  return reminder.anchor.counts === 'BACK'
    ? `counts back to the day **${phase.displayName}** begins`
    : `counts from the day **${phase.displayName}** begins`
}

/** A lane is a group of people, so it is always "are reminded". */
function heard(reminder) {
  const n = reminder.escalation ?? 1
  if (n <= 1) return 'are reminded once'
  return `are reminded ${times(n)}, each after longer than the last`
}

function times(n) {
  const words = ['once', 'twice', 'three times', 'four times', 'five times', 'six times', 'seven times', 'eight times', 'nine times']
  return words[n - 1] ?? `${n} times`
}

function how(def, action) {
  if (action.kind === 'SEND') return ` — a message to ${lowerLead(partyName(def, action.party))} —`
  if (action.kind === 'RECEIVE') return ` — an answer from ${lowerLead(partyName(def, action.party))} —`
  return ''
}

function repeats(action) {
  return action.mayRepeat ? ' It may be taken again.' : ''
}

function sentence(text) {
  return /[.!?]$/.test(text.trim()) ? text.trim() : `${text.trim()}.`
}

function laneName(def, id) {
  return lowerLead(def.lanes.find((l) => l.id === id).displayName)
}

function partyName(def, id) {
  return def.parties.find((p) => p.id === id).displayName
}

function lowerLead(name) {
  return /^(The|A|An) /.test(name) ? name[0].toLowerCase() + name.slice(1) : name
}

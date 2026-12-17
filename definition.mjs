// Reading a process definition and checking it says what a picture needs.
//
// The shape: a name, lanes, parties, Phases in order each with the action that
// enters it, and reminders. No arrows: every
// arrow in the picture is worked out from the order.
//
// The command refuses a definition it cannot draw honestly rather than drawing
// something that is not in it.

import { readFileSync } from 'node:fs'

const KINDS = ['TASK', 'SEND', 'RECEIVE']

export function readDefinition(path) {
  let raw
  try {
    raw = JSON.parse(readFileSync(path, 'utf8'))
  } catch (e) {
    throw new Error(`${path}: not readable as a definition — ${e.message}`)
  }
  checkDefinition(raw, path)
  return raw
}

/** Refuse a definition a picture could not honestly be drawn from. */
export function checkDefinition(d, path) {
  const fail = (message) => {
    throw new Error(`${path}: ${message}`)
  }
  const nonEmpty = (v) => typeof v === 'string' && v.trim().length > 0

  if (!nonEmpty(d.id)) fail('needs an "id"')
  if (!nonEmpty(d.displayName)) fail('needs a "displayName" — the process\'s business name')
  if (!d.source || !['hand-written', 'code'].includes(d.source.kind)) {
    fail('needs "source.kind" of either "hand-written" or "code"')
  }
  if (!Array.isArray(d.lanes) || d.lanes.length === 0) fail('needs at least one lane')
  if (!Array.isArray(d.phases) || d.phases.length === 0) fail('needs at least one Phase')

  const laneIds = new Set()
  for (const lane of d.lanes) {
    if (!nonEmpty(lane.id) || !nonEmpty(lane.displayName)) fail('every lane needs an "id" and a "displayName"')
    if (laneIds.has(lane.id)) fail(`two lanes share the id "${lane.id}"`)
    laneIds.add(lane.id)
  }

  const partyIds = new Set()
  for (const party of d.parties ?? []) {
    if (!nonEmpty(party.id) || !nonEmpty(party.displayName)) fail('every party needs an "id" and a "displayName"')
    if (partyIds.has(party.id)) fail(`two parties share the id "${party.id}"`)
    partyIds.add(party.id)
  }

  const phaseIds = new Set()
  const outcomeIds = new Set()
  d.phases.forEach((phase, i) => {
    const at = `Phase ${i + 1}`
    if (!nonEmpty(phase.id) || !nonEmpty(phase.displayName)) fail(`${at} needs an "id" and a "displayName"`)
    if (phaseIds.has(phase.id)) fail(`two Phases share the id "${phase.id}"`)
    phaseIds.add(phase.id)
    if (!nonEmpty(phase.description)) fail(`${at} ("${phase.displayName}") needs a "description": when it is entered, in words`)

    for (const work of phase.otherWork ?? []) {
      checkAction(work, `work in "${phase.displayName}" that does not advance it`, { advancing: false })
    }
    for (const work of phase.endingWork ?? []) {
      checkAction(work, `work in "${phase.displayName}" that ends the process`, { advancing: false })
    }
    for (const outcome of phase.outcomes ?? []) {
      checkOutcome(outcome, phase, i)
    }

    const action = phase.advancingAction
    const date = phase.advancingDate
    if (i === 0) {
      if (action) fail(`the first Phase ("${phase.displayName}") is entered by nothing, so its "advancingAction" must be null`)
      if (date) fail(`the first Phase ("${phase.displayName}") is entered by nothing, so it cannot name an "advancingDate"`)
      return
    }
    if (action && date) {
      fail(`${at} ("${phase.displayName}") is entered either by somebody doing something or by a date arriving, not both`)
    }
    if (date) {
      checkDate(date, phase)
      return
    }
    if (!action) {
      fail(`${at} ("${phase.displayName}") needs an "advancingAction": the action that enters it, or an "advancingDate": the date that does`)
    }
    checkAction(action, `the action entering "${phase.displayName}"`, { advancing: true })
    if (action.refusal && i < 2) {
      fail(`"${action.displayName}" names a refusal, but there is no Phase to return to`)
    }
  })

  /**
   * A date arriving is not work either: nobody makes a date come, so it names no
   * kind, no lane and no party, and there is no checklist to do first and nothing
   * to refuse or repeat.
   */
  function checkDate(date, phase) {
    const at = `the date entering "${phase.displayName}"`
    if (!nonEmpty(date.id) || !nonEmpty(date.displayName)) fail(`${at} needs an "id" and a "displayName"`)
    for (const word of ['kind', 'lane', 'party', 'checklist', 'refusal', 'mayRepeat']) {
      if (date[word] !== undefined) fail(`${at} is not work — nobody makes a date arrive — so it cannot say "${word}"`)
    }
  }

  /**
   * An ending nobody chose is not work: nobody takes it, so it names no kind, no
   * lane, no party and no checklist, and it cannot be refused or taken again.
   * The last Phase is where the process rests, so it has no other
   * way to end.
   */
  function checkOutcome(outcome, phase, i) {
    const at = `the ending "${outcome.displayName ?? ''}" of "${phase.displayName}"`
    if (!nonEmpty(outcome.id) || !nonEmpty(outcome.displayName)) {
      fail(`every ending of "${phase.displayName}" that nobody chose needs an "id" and a "displayName"`)
    }
    if (outcomeIds.has(outcome.id)) fail(`two endings share the id "${outcome.id}"`)
    outcomeIds.add(outcome.id)
    for (const word of ['kind', 'lane', 'party', 'checklist', 'refusal', 'mayRepeat']) {
      if (outcome[word] !== undefined) {
        fail(`${at} is not work — nobody takes it — so it cannot say "${word}"`)
      }
    }
    if (i === d.phases.length - 1) {
      fail(`${at} is on the last Phase, where the process already rests, so there is nothing for it to end`)
    }
  }

  /** Everything an action must say, whether or not it moves the process on. */
  function checkAction(action, at, { advancing }) {
    if (!nonEmpty(action.id) || !nonEmpty(action.displayName)) fail(`${at} needs an "id" and a "displayName"`)
    if (!KINDS.includes(action.kind)) fail(`the action "${action.displayName}" needs a "kind" of ${KINDS.join(', ')}`)
    if (!laneIds.has(action.lane)) fail(`the action "${action.displayName}" names a lane, "${action.lane}", that is not in "lanes"`)
    if (action.kind !== 'TASK') {
      if (!partyIds.has(action.party)) {
        fail(`the action "${action.displayName}" is a message, so it needs a "party" from "parties"; it says "${action.party ?? 'nothing'}"`)
      }
    } else if (action.party) {
      fail(`the action "${action.displayName}" is a task and cannot name a party`)
    }
    for (const item of action.checklist ?? []) {
      if (!nonEmpty(item.id) || !nonEmpty(item.displayName)) {
        fail(`every checklist item of "${action.displayName}" needs an "id" and a "displayName"`)
      }
    }
    if (action.refusal !== undefined && !nonEmpty(action.refusal)) {
      fail(`the refusal of "${action.displayName}" needs a name, or the "refusal" should be left out`)
    }
    // Work that does not advance the Phase enters nothing, so it can neither be
    // refused back a Phase nor be "taken again" — it never left.
    if (!advancing) {
      if (action.refusal !== undefined) fail(`"${action.displayName}" does not advance the Phase, so it cannot name a refusal`)
      if (action.mayRepeat !== undefined) fail(`"${action.displayName}" does not advance the Phase, so it is already work that can be done again`)
    }
  }

  const reminderIds = new Set()
  for (const reminder of d.reminders ?? []) {
    if (!nonEmpty(reminder.id) || !nonEmpty(reminder.displayName)) fail('every reminder needs an "id" and a "displayName"')
    if (reminderIds.has(reminder.id)) fail(`two reminders share the id "${reminder.id}"`)
    reminderIds.add(reminder.id)
    if (!laneIds.has(reminder.lane)) fail(`the reminder "${reminder.displayName}" names a lane, "${reminder.lane}", that is not in "lanes"`)
    const anchor = reminder.anchor
    if (!anchor || anchor.kind !== 'PHASE_START') {
      fail(`the reminder "${reminder.displayName}" needs an "anchor" of kind "PHASE_START" — the only anchor a picture can draw today`)
    }
    if (!phaseIds.has(anchor.phase)) {
      fail(`the reminder "${reminder.displayName}" counts from a Phase, "${anchor.phase}", that is not in "phases"`)
    }
    // A reminder counts forward from the day a Phase begins, or back to it — a
    // lead time before a window opens. Counting back is
    // drawn on the Phase before, because that is where the waiting happens.
    if (anchor.counts !== undefined && !['FORWARD', 'BACK'].includes(anchor.counts)) {
      fail(`the reminder "${reminder.displayName}" says it counts "${anchor.counts}"; it counts either "FORWARD" from a Phase or "BACK" to one`)
    }
    if (anchor.counts === 'BACK' && d.phases[0].id === anchor.phase) {
      fail(`the reminder "${reminder.displayName}" counts back to the first Phase, so there is no waiting before it to draw the clock on`)
    }
    if (reminder.escalation !== undefined && !(Number.isInteger(reminder.escalation) && reminder.escalation > 0)) {
      fail(`the reminder "${reminder.displayName}" has an "escalation" that is not a whole number of reminders`)
    }
  }
}

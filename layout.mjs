// Working out the picture from the definition.
//
// The definition holds no arrows. Everything below is derived:
//
//   * the work that enters a Phase is drawn inside the Phase before it, after
//     the checklist that must be done first;
//   * an action that may be taken again is drawn again as the first work of
//     the Phase it entered, with the repeat mark;
//   * a message sent to a party is followed by that party's answer arriving, and
//     the line to that party goes round anything in its way;
//   * a refusal draws a decision after the Phase: on one way, and back one
//     Phase on the other, because refusing leaves things as they were before
//     the request was made;
//   * a reminder is one waiting clock on the edge of the Phase it counts from,
//     however many times it escalates, and one counting back to a Phase hangs on
//     the Phase before, where the waiting happens;
//   * a Phase entered by a date arriving has the standard's waiting clock on the
//     way into it, because nobody makes a date come;
//   * an ending nobody chose hangs off the work the process was on when it came,
//     named on the way out to an end of its own;
//   * the first Phase begins with the start; the last Phase, where nothing is
//     done, sits in the first lane and holds the end;
//   * every arrow between Phases comes from their order, and carries the words
//     the Phase it enters already uses to say when it is entered, and the picture
//     is made tall enough above that row to hold them.
//
// Out comes absolute pixel geometry — boxes, circles, lines, words — that both
// the picture and the BPMN 2.0 file beside it are written from, so the two can
// never disagree.

import { colour, face, size } from './theme.mjs'
import { measure, wrap, widest } from './text.mjs'
import { settingsFrom } from './settings.mjs'

const K = {
  margin: 28,
  titleBar: 30, // the rotated process name down the left edge
  laneHead: 40, // the rotated lane name
  lanePadTop: 44, // room for a Phase box's header above its row of work
  lanePadBottom: 16,
  phasePadX: 26,
  phaseHeader: 26,
  nodeGap: 30,
  phaseGap: 64,
  nodeMinW: 116,
  nodeMaxW: 196,
  nodeWrapW: 150,
  lineH: 15,
  event: 34,
  gateway: 42,
  gatewayGap: 22,
  edgeWrapW: 132,
  reminderGap: 48,
  stayingRowGap: 18, // between a Phase's row of work and the work that stays put
  outcomeLabelLine: 13, // a line of the name carried by a way out nobody chose
  edgeNamePad: 24, // breathing room either end of a name drawn down an edge
  edgeLine: 13, // a line of the words carried above an arrow
  edgeWordsGap: 9, // between those words and the arrow they sit above
  headroom: 10, // the least room left above the topmost words on the picture
  overheadGap: 10, // between the way back over the top and the words beneath it
  partyGap: 50,
  partyH: 54,
  cornerGap: 22,
}

export function layout(def, settings = settingsFrom()) {
  const lanes = def.lanes
  const laneIndex = new Map(lanes.map((l, i) => [l.id, i]))
  const parties = def.parties ?? []
  const reminders = def.reminders ?? []

  // ---- what goes inside each Phase box, in order -------------------------
  const boxes = def.phases.map((phase, i) => {
    const contents = contentsOf(def, i)
    return {
      phase,
      index: i,
      contents,
      // Which lanes the Phase reaches into. A Phase where nothing at all is done
      // — the waiting before a date arrives — still sits somewhere: with the
      // work that entered it.
      lanes: [...new Set(contents.map((n) => n.lane))].sort((a, b) => laneIndex.get(a) - laneIndex.get(b)),
    }
  })
  for (const box of boxes) {
    if (!box.lanes.length) box.lanes = [box.phase.advancingAction?.lane ?? def.lanes[0].id]
  }

  // ---- size every node to its words --------------------------------------
  let nodeH = 0
  for (const box of boxes) {
    for (const node of box.contents) {
      if (isEvent(node.kind)) {
        node.w = K.event
        node.h = K.event
        continue
      }
      node.lines = wrap(node.label, face.body.file, size.node, K.nodeWrapW)
      node.w = clamp(widest(node.lines, face.body.file, size.node) + 24, K.nodeMinW, K.nodeMaxW)
      node.h = Math.max(62, node.lines.length * K.lineH + 30)
      nodeH = Math.max(nodeH, node.h)
    }
  }
  nodeH = nodeH || 62
  for (const box of boxes) for (const node of box.contents) if (!isEvent(node.kind)) node.h = nodeH

  // An ending nobody chose is named on the arrow that reaches it, and that name
  // sits between the row of work and the ending itself — so the gap below the
  // row has to be deep enough to hold the longest of them.
  let outcomeLabelH = 0
  for (const box of boxes) {
    for (const node of box.contents) {
      if (!node.outcome) continue
      node.words = wrap(node.label, face.body.file, size.edge, K.edgeWrapW)
      node.labelW = widest(node.words, face.body.file, size.edge)
      outcomeLabelH = Math.max(outcomeLabelH, node.words.length * K.outcomeLabelLine + 8)
    }
  }
  const stayGap = K.stayingRowGap + outcomeLabelH

  // ---- lane bands ---------------------------------------------------------
  // A name drawn down an edge runs along that edge's HEIGHT, so a band must be
  // at least as tall as the words it carries or it cuts its own name in half
  // (a two-Phase picture once lost the first letter of its name this way).
  // Where a band is grown to fit a name, its row of work is lifted by half the
  // growth, so the work stays in the middle of the band it sits in.
  const laneHasReminder = new Set(reminders.map((r) => r.lane))
  // Work that leaves you where you are goes on its own row inside the Phase, so
  // the way on cannot be mistaken for running through it.
  const laneHasStayingWork = new Set(
    boxes.flatMap((box) => box.contents.filter((n) => n.staysHere).map((n) => n.lane)),
  )
  const rowH = nodeH
  const bands = lanes.map((lane) => {
    const extra =
      (laneHasStayingWork.has(lane.id) ? stayGap + rowH : 0) +
      (laneHasReminder.has(lane.id) ? K.reminderGap + rowH : 0)
    const work = K.lanePadTop + rowH + K.lanePadBottom + extra
    const name = measure(lane.displayName, face.bodyStrong.file, size.laneName, `lane "${lane.displayName}"`)
    return { id: lane.id, name: lane.displayName, work, h: Math.max(work, name + K.edgeNamePad) }
  })

  // The process's name runs the whole height of the pool, so it is the pool,
  // not a single band, that has to be long enough; the bands share the growth.
  const titleNeeds =
    measure(def.displayName, face.display.file, size.processName, `the process name "${def.displayName}"`) + K.edgeNamePad
  const short = titleNeeds - bands.reduce((sum, band) => sum + band.h, 0)
  if (short > 0) for (const band of bands) band.h += short / bands.length

  const laneGeometry = []
  let y = K.margin
  for (const band of bands) {
    laneGeometry.push({ id: band.id, name: band.name, y, h: band.h, lift: (band.h - band.work) / 2 })
    y += band.h
  }
  let poolY = K.margin
  const poolH = y - poolY
  const rowTop = (laneId) => {
    const band = laneGeometry[laneIndex.get(laneId)]
    return band.y + K.lanePadTop + band.lift
  }
  /** The row a lane's work-that-stays sits on, beneath its row of work. */
  const stayingTop = (laneId) => rowTop(laneId) + rowH + stayGap
  /** How far down a lane's rows reach, so a reminder hangs below all of them. */
  const stayingBottom = (laneId) =>
    laneHasStayingWork.has(laneId) ? stayingTop(laneId) + rowH : rowTop(laneId) + rowH

  // ---- what each step between Phases carries ------------------------------
  // The arrow into a Phase says, in that Phase's own words, when it is entered,
  // so no label is ever keyed to a Phase's name. A refusal puts a decision in
  // the gap after the Phase: one way on, one way back.
  const steps = boxes.slice(0, -1).map((box, i) => {
    const next = def.phases[i + 1]
    const lines = wrap(next.description, face.body.file, size.edge, K.edgeWrapW)
    const refusal = next.advancingAction?.refusal ?? null
    const labelW = widest(lines, face.body.file, size.edge)
    const dateLines = next.advancingDate
      ? wrap(next.advancingDate.displayName, face.body.file, size.edge, K.edgeWrapW)
      : []
    const dateW = widest(dateLines, face.body.file, size.edge)
    return {
      box,
      next: boxes[i + 1],
      back: refusal ? boxes[i - 1] : null,
      lines,
      labelW,
      refusal,
      // Room for the decision, then room for the words, with enough either side
      // that they never touch a Phase box.
      // Nobody makes a date arrive, so the wait for one is drawn on the way into
      // the Phase it enters, as the standard's own waiting clock.
      waitsFor: next.advancingDate ?? null,
      dateLines,
      dateW,
      gap:
        (refusal ? K.gatewayGap + K.gateway : 0) +
        (next.advancingDate ? K.gatewayGap + Math.max(K.event, dateW) : 0) +
        Math.max(K.phaseGap, labelW + 40),
      gateway: null,
      clock: null,
    }
  })

  // The words above a step run upwards from the row they sit on, and nothing
  // used to make the picture tall enough to hold them: a description of nine
  // lines ran off the top and lost its first line, silently. This is the floor
  // the lane bands have, in the one place that still had none.
  let wordsMin = Infinity
  for (const step of steps) {
    const ay = rowTop(anchorOf(step.box, lastOf(step.box), rowTop, rowH).lane) + rowH / 2
    wordsMin = Math.min(wordsMin, wordsTop({ labelAt: [0, ay], lines: step.lines }))
  }
  // The way back from a refusal runs over the top of everything, so it runs over
  // the words too rather than through them, which would leave the line looking
  // broken where the words mask it.
  const overhead = (top) =>
    steps.some((step) => step.refusal) ? Math.min(top + 12, wordsMin - K.overheadGap) : top + 12
  const headroom = Math.max(0, K.headroom - Math.min(wordsMin, overhead(poolY)))
  if (headroom > 0) {
    for (const band of laneGeometry) band.y += headroom
    poolY += headroom
    wordsMin += headroom
  }
  const overheadY = overhead(poolY)

  // ---- reminders, grouped by the Phase they count from --------------------
  const byAnchor = new Map()
  const phaseOrder = def.phases.map((phase) => phase.id)
  for (const reminder of reminders) {
    // Counting back to a Phase means waiting in the Phase before it, so that is
    // where the clock hangs.
    const on =
      reminder.anchor.counts === 'BACK'
        ? phaseOrder[phaseOrder.indexOf(reminder.anchor.phase) - 1]
        : reminder.anchor.phase
    const list = byAnchor.get(on) ?? []
    list.push(reminder)
    byAnchor.set(on, list)
  }

  // ---- place the Phase boxes left to right, with each Phase's reminders
  //      hanging beneath it; the next Phase starts clear of them ------------
  const poolX = K.margin + K.titleBar
  const reminderNodes = []
  let reminderRight = 0
  let x = poolX + K.laneHead + K.phasePadX
  for (const box of boxes) {
    const used = box.lanes
    const chain = chainOf(box)
    const staying = box.contents.filter((n) => n.staysHere && !n.outcome)
    // A way out nobody chose starts past the end of the row of work, so its arrow
    // always runs forwards, and each one is given a slot wide enough for its name.
    const endings = box.contents.filter((n) => n.outcome)
    const chainW = rowWidth(chain)
    const endingsW = endings.length
      ? K.nodeGap + endings.reduce((w, n) => w + slotOf(n), 0) + K.nodeGap * (endings.length - 1)
      : 0
    // A Phase with nothing in it takes its width from its own name, since it has
    // nothing else to take it from. One with work in it is sized by the work, as
    // it always was, so no picture already drawn moves.
    const nameW = box.contents.length
      ? 0
      : measure(box.phase.displayName, face.display.file, size.phaseName, `the Phase "${box.phase.displayName}"`) + 28
    box.w = Math.max(chainW + endingsW, rowWidth(staying), nameW) + K.phasePadX * 2
    box.x = x
    // A Phase box wraps the row of work inside it, so it follows the same
    // lifted row the work does when a band is grown to fit its name (#1519),
    // and reaches down over the row of work that stays put (#1522).
    box.y = rowTop(used[0]) - K.phaseHeader - 12
    // How far down the box reaches is asked of each lane it spans: only a lane
    // this Phase gives staying work to has a second row, so a Phase spanning
    // lanes cannot reach for a row the last lane does not have.
    const stayingLanes = new Set([...staying, ...endings].map((n) => n.lane))
    const bottomOf = (laneId) => (stayingLanes.has(laneId) ? stayingTop(laneId) : rowTop(laneId)) + rowH
    box.h = Math.max(...used.map(bottomOf)) + 12 - box.y
    let nx = box.x + K.phasePadX
    for (const node of chain) {
      node.x = nx
      node.y = rowTop(node.lane) + (rowH - node.h) / 2
      nx += node.w + K.nodeGap
    }
    let sx = box.x + K.phasePadX
    for (const node of staying) {
      node.x = sx
      node.y = stayingTop(node.lane) + (rowH - node.h) / 2
      sx += node.w + K.nodeGap
    }
    let ex = box.x + K.phasePadX + chainW + K.nodeGap
    for (const node of endings) {
      const slot = slotOf(node)
      node.x = ex + (slot - node.w) / 2
      node.y = stayingTop(node.lane) + (rowH - node.h) / 2
      ex += slot + K.nodeGap
    }
    const step = steps[box.index]
    if (step?.waitsFor) {
      const anchor = anchorOf(box, lastOf(box), rowTop, rowH)
      const slot = Math.max(K.event, step.dateW)
      step.clock = {
        id: step.waitsFor.id,
        kind: 'clock',
        label: step.waitsFor.displayName,
        lines: step.dateLines,
        lane: anchor.lane,
        x: box.x + box.w + K.gatewayGap + (slot - K.event) / 2,
        y: anchor.y + anchor.h / 2 - K.event / 2,
        w: K.event,
        h: K.event,
      }
    }
    if (step?.refusal) {
      const anchor = anchorOf(box, lastOf(box), rowTop, rowH)
      step.gateway = {
        id: `${box.phase.id}__decision`,
        kind: 'gateway',
        label: '',
        lane: anchor.lane,
        x: box.x + box.w + K.gatewayGap,
        y: anchor.y + anchor.h / 2 - K.gateway / 2,
        w: K.gateway,
        h: K.gateway,
      }
    }
    x += box.w + (step ? step.gap : K.phaseGap)
    ;(byAnchor.get(box.phase.id) ?? []).forEach((reminder, n) => {
      const cx = clockX(box, n)
      const laneTop = stayingBottom(reminder.lane) + K.reminderGap
      const clock = {
        id: `${reminder.id}__clock`,
        kind: 'timer',
        label: '',
        lane: reminder.lane,
        attachedTo: box.phase.id,
        x: cx - K.event / 2,
        y: box.y + box.h - K.event / 2,
        w: K.event,
        h: K.event,
      }
      const label = escalationLabel(reminder, def)
      const message = {
        id: `${reminder.id}__message`,
        kind: 'send',
        label: `Remind ${lowerLead(laneName(lanes, reminder.lane))}`,
        lane: reminder.lane,
        x: cx + 34,
        y: laneTop,
        w: 0,
        h: rowH,
      }
      message.lines = wrap(message.label, face.body.file, size.node, K.nodeWrapW)
      message.w = clamp(widest(message.lines, face.body.file, size.node) + 24, K.nodeMinW, K.nodeMaxW)
      const stop = {
        id: `${reminder.id}__end`,
        kind: 'end',
        label: '',
        lane: reminder.lane,
        x: message.x + message.w + K.nodeGap,
        y: laneTop + (rowH - K.event) / 2,
        w: K.event,
        h: K.event,
      }
      reminderNodes.push({ reminder, clock, message, stop, label })
      const right = Math.max(stop.x + stop.w, cx + 8 + measure(label, face.body.file, size.edge, label))
      reminderRight = Math.max(reminderRight, right)
      // The Phase after this one starts clear of the reminder, so the arrow
      // into it never runs through the reminder's words.
      x = Math.max(x, right + K.phaseGap)
    })
  }
  const contentRight = Math.max(x - K.phaseGap, reminderRight) + K.phasePadX
  const poolW = contentRight - poolX

  // ---- the party's box beneath the lanes ----------------------------------
  const partyY = poolY + poolH + K.partyGap
  const partyBoxes = parties.map((p, i) => ({
    id: p.id,
    name: p.displayName,
    x: poolX,
    y: partyY + i * (K.partyH + 16),
    w: poolW,
    h: K.partyH,
  }))

  // ---- arrows --------------------------------------------------------------
  const edges = []
  const messages = []
  for (const box of boxes) {
    const chain = chainOf(box)
    for (let i = 0; i + 1 < chain.length; i++) {
      edges.push(link(chain[i], chain[i + 1]))
    }
    // Work that finishes things is the one piece off the chain with an arrow:
    // it runs to an end of its own.
    for (const node of box.contents.filter((n) => n.endsHere)) {
      edges.push(link(node, box.contents.find((n) => n.id === `${node.id}__end`)))
    }
    // An ending nobody chose leaves the work the process was on when it came,
    // runs along that row and drops into an end of its own, carrying the name of
    // the ending, because nothing else on the picture says what happened.
    for (const node of box.contents.filter((n) => n.outcome)) {
      edges.push(outcomeEdge(anchorOf(box, lastOf(box), rowTop, rowH), node))
    }
  }
  for (const step of steps) {
    const a = step.box
    const b = step.next
    if (step.clock) {
      const c = step.clock
      edges.push({
        id: `${a.phase.id}__to__${c.id}`,
        kind: 'sequence',
        from: a.phase.id,
        to: c.id,
        points: [[a.x + a.w, c.y + c.h / 2], [c.x, c.y + c.h / 2]],
      })
      edges.push(gatewayOnward(c, b, anchorOf(b, firstOf(b), rowTop, rowH), step.lines))
      continue
    }
    if (!step.gateway) {
      edges.push(linkBoxes(a, b, anchorOf(a, lastOf(a), rowTop, rowH), anchorOf(b, firstOf(b), rowTop, rowH), step.lines))
      continue
    }
    const g = step.gateway
    edges.push({
      id: `${a.phase.id}__to__${g.id}`,
      kind: 'sequence',
      from: a.phase.id,
      to: g.id,
      points: [[a.x + a.w, g.y + g.h / 2], [g.x, g.y + g.h / 2]],
    })
    edges.push(gatewayOnward(g, b, anchorOf(b, firstOf(b), rowTop, rowH), step.lines))
    edges.push(refusalEdge(g, step.back, step.refusal, overheadY))
  }
  for (const { clock, message, stop, label } of reminderNodes) {
    edges.push({
      id: `${clock.id}__to__${message.id}`,
      kind: 'sequence',
      label,
      from: clock.id,
      to: message.id,
      labelAt: [clock.x + clock.w / 2 + 8, message.y - 9],
      points: [
        [clock.x + clock.w / 2, clock.y + clock.h],
        [clock.x + clock.w / 2, message.y + message.h / 2],
        [message.x, message.y + message.h / 2],
      ],
    })
    edges.push(link(message, stop))
  }
  for (const box of boxes) {
    for (const node of box.contents) {
      if (!node.party) continue
      const party = partyBoxes.find((p) => p.id === node.party)
      const down = messageDrop(box, node, party, stayingTop(node.lane))
      messages.push(
        node.kind === 'send'
          ? { id: `${node.id}__to__${party.id}`, from: node.id, to: party.id, points: down }
          : { id: `${party.id}__to__${node.id}`, from: party.id, to: node.id, points: [...down].reverse() },
      )
    }
  }

  const nodes = [
    ...boxes.flatMap((b) => b.contents),
    ...steps.filter((t) => t.gateway).map((t) => t.gateway),
    ...steps.filter((t) => t.clock).map((t) => t.clock),
    ...reminderNodes.flatMap((r) => [r.clock, r.message, r.stop]),
  ]
  const corner = def.source.kind === 'hand-written' ? cornerWords(def, settings) : null
  const cornerH = corner ? K.cornerGap : 0

  return {
    def,
    settings,
    width: poolX + poolW + K.margin,
    height: (partyBoxes.at(-1)?.y ?? poolY + poolH) + (partyBoxes.length ? K.partyH : 0) + K.margin,
    pool: { x: poolX, y: poolY, w: poolW, h: poolH, name: def.displayName, titleX: K.margin },
    lanes: laneGeometry.map((l) => ({ ...l, x: poolX, w: poolW })),
    boxes,
    steps,
    nodes,
    edges,
    messages,
    parties: partyBoxes,
    corner,
    cornerH,
    K,
  }
}

// ---------------------------------------------------------------------------

function contentsOf(def, i) {
  const phase = def.phases[i]
  const next = def.phases[i + 1]
  const out = []

  if (i === 0) {
    out.push({
      id: `${phase.id}__start`,
      kind: 'start',
      label: '',
      lane: next?.advancingAction?.lane ?? def.lanes[0].id,
      phase: phase.id,
    })
  }
  const entering = phase.advancingAction
  // An action that may be taken again is drawn again here, at the start of the
  // Phase it entered, with the repeat mark.
  if (entering?.mayRepeat) {
    out.push({
      id: `${entering.id}__again`,
      kind: shapeOf(entering.kind),
      label: entering.displayName,
      lane: entering.lane,
      phase: phase.id,
      party: entering.party,
      loop: true,
      derived: true,
    })
  }
  // A message sent to a party is followed by that party's answer arriving.
  if (entering && entering.kind === 'SEND') {
    const party = def.parties.find((p) => p.id === entering.party)
    out.push({
      id: `${entering.id}__answer`,
      kind: 'receive',
      label: `${party.displayName}'s answer`,
      lane: entering.lane,
      phase: phase.id,
      party: party.id,
      derived: true,
    })
  }
  if (next && !next.advancingDate) {
    const action = next.advancingAction
    for (const item of action.checklist ?? []) {
      out.push({ id: item.id, kind: 'task', label: item.displayName, lane: action.lane, phase: phase.id, checklistOf: action.id })
    }
    out.push({
      id: action.id,
      kind: shapeOf(action.kind),
      label: action.displayName,
      lane: action.lane,
      phase: phase.id,
      party: action.party,
      refusal: action.refusal,
      enters: next.id,
    })
  } else if (!next) {
    // The last Phase, where nothing is done, sits in the first lane (#1479).
    out.push({ id: `${phase.id}__end`, kind: 'end', label: '', lane: def.lanes[0].id, phase: phase.id })
  }
  // Work that leaves you where you are sits inside the Phase joined to nothing,
  // after the work that moves the process on, so a reader sees both and sees
  // which one is the way out.
  for (const work of phase.otherWork ?? []) {
    out.push({
      id: work.id,
      kind: shapeOf(work.kind),
      label: work.displayName,
      lane: work.lane,
      phase: phase.id,
      party: work.party,
      staysHere: true,
    })
  }
  // Work that finishes things sits on the same row, and unlike the work that
  // leaves you where you are it has a way out — to an end of its own, so a
  // reader sees that this one is over.
  for (const work of phase.endingWork ?? []) {
    out.push({
      id: work.id,
      kind: shapeOf(work.kind),
      label: work.displayName,
      lane: work.lane,
      phase: phase.id,
      party: work.party,
      staysHere: true,
      endsHere: true,
    })
    out.push({
      id: `${work.id}__end`,
      kind: 'end',
      label: '',
      lane: work.lane,
      phase: phase.id,
      staysHere: true,
      derived: true,
    })
  }
  // An ending nobody chose: not work, so nobody's turn and no lane of its own. It
  // is drawn where the process was standing when it came — the lane of the work
  // it leaves — and it is off the chain, so the way on is never in doubt.
  const standing = out.filter((node) => !node.staysHere).at(-1)
  for (const outcome of phase.outcomes ?? []) {
    out.push({
      id: outcome.id,
      kind: 'end',
      label: outcome.displayName,
      lane: standing.lane,
      phase: phase.id,
      staysHere: true,
      outcome: true,
    })
  }
  return out
}

/**
 * The line from a piece of work down to the party it speaks to. It drops
 * straight from the middle of the work when the way is clear, which is what
 * every picture drawn so far does. When a Phase carries work beneath that row,
 * a straight drop would run through it and the work would read as though it
 * were speaking to the party — so the line turns in the empty band between the
 * two rows, crosses to the nearest clear place, and goes down from there.
 */
function messageDrop(box, node, party, stayingTop) {
  const cx = node.x + node.w / 2
  const top = node.y + node.h
  const below = box.contents.filter((other) => other !== node && other.y >= top)
  const clear = (x) => below.every((other) => x < other.x - 8 || x > other.x + other.w + 8)
  if (!below.length || clear(cx)) return [[cx, top], [cx, party.y]]
  // Look outwards from the middle of the work for somewhere clear, staying
  // inside the Phase; if the row is full, go round the Phase box entirely.
  const turn = (top + stayingTop) / 2
  const left = box.x + 10
  const right = box.x + box.w - 10
  let found = null
  for (let step = 2; step <= box.w && found === null; step += 2) {
    for (const x of [cx - step, cx + step]) {
      if (x >= left && x <= right && clear(x)) {
        found = x
        break
      }
    }
  }
  const exit = found ?? box.x + box.w + K.phaseGap / 2
  return [[cx, top], [cx, turn], [exit, turn], [exit, party.y]]
}

/** How wide an ending nobody chose sits, so its name has room above it. */
function slotOf(node) {
  return Math.max(node.w, node.labelW)
}

/**
 * Out of the work the process was on and down into an ending nobody chose. The
 * turn is made under the ending itself, so several of them never cross, and the
 * name sits above the end it belongs to.
 */
function outcomeEdge(from, to) {
  const ay = from.y + from.h / 2
  const cx = to.x + to.w / 2
  return {
    id: `${from.id}__to__${to.id}`,
    kind: 'sequence',
    lines: to.words,
    labelAt: [cx, to.y - 6],
    from: from.id,
    to: to.id,
    points: [
      [from.x + from.w, ay],
      [cx, ay],
      [cx, to.y],
    ],
  }
}

function shapeOf(kind) {
  return kind === 'SEND' ? 'send' : kind === 'RECEIVE' ? 'receive' : 'task'
}

/**
 * Where a Phase's waiting clock sits on its bottom edge: in the widest gap
 * between the work inside it, so it never lands on a message line, which
 * always leaves a box from the middle of its bottom edge.
 */
function clockX(box, nth) {
  const gaps = []
  for (let i = 0; i + 1 < box.contents.length; i++) {
    const a = box.contents[i]
    const b = box.contents[i + 1]
    gaps.push({ mid: (a.x + a.w + b.x) / 2, width: b.x - a.x - a.w })
  }
  gaps.sort((p, q) => q.width - p.width || p.mid - q.mid)
  const chosen = gaps[nth] ?? gaps[0]
  return chosen ? chosen.mid : box.x + box.w / 2
}

function isEvent(kind) {
  return kind === 'start' || kind === 'end' || kind === 'timer'
}

function clamp(v, lo, hi) {
  return Math.max(lo, Math.min(hi, v))
}

function laneName(lanes, id) {
  return lanes.find((l) => l.id === id).displayName
}

function lowerLead(name) {
  return /^(The|A|An) /.test(name) ? name[0].toLowerCase() + name.slice(1) : name
}

function escalationLabel(reminder, def) {
  const n = reminder.escalation ?? 1
  // A clock hanging on a Phase means one thing counting forward and another
  // counting back, so a reminder that counts back says which Phase it counts to.
  const counting =
    reminder.anchor.counts === 'BACK'
      ? `${reminder.displayName}, counting back to ${def.phases.find((p) => p.id === reminder.anchor.phase).displayName}`
      : reminder.displayName
  if (n <= 1) return counting
  const ordinals = ['1st', '2nd', '3rd', '4th', '5th', '6th', '7th', '8th', '9th']
  return `${counting}: ${ordinals.slice(0, n).join(', ')} reminder`
}

function cornerWords(def, settings) {
  const asOf = def.source.asOf ? `, as of ${def.source.asOf}` : ''
  return `${settings.cornerWords}${asOf}`
}

function rowWidth(nodes) {
  return nodes.length ? nodes.reduce((w, n) => w + n.w, 0) + K.nodeGap * (nodes.length - 1) : 0
}

/**
 * Where an arrow leaves or reaches a Phase: the work at that end of it, or, when
 * nothing at all is done there, the row the Phase sits on.
 */
function anchorOf(box, node, rowTop, rowH) {
  return node ?? { lane: box.lanes[0], y: rowTop(box.lanes[0]), h: rowH }
}

/** What the arrows run through: work that stays put is joined to nothing. */
function chainOf(box) {
  return box.contents.filter((node) => !node.staysHere)
}

function firstOf(box) {
  return chainOf(box)[0]
}

function lastOf(box) {
  return chainOf(box).at(-1)
}

function link(a, b, label) {
  const ay = a.y + a.h / 2
  const by = b.y + b.h / 2
  const points =
    Math.abs(ay - by) < 0.5
      ? [[a.x + a.w, ay], [b.x, by]]
      : [[a.x + a.w, ay], [a.x + a.w + (b.x - a.x - a.w) / 2, ay], [a.x + a.w + (b.x - a.x - a.w) / 2, by], [b.x, by]]
  return { id: `${a.id}__to__${b.id}`, kind: 'sequence', label, from: a.id, to: b.id, points }
}

function linkBoxes(a, b, aNode, bNode, lines) {
  const ay = aNode.y + aNode.h / 2
  const by = bNode.y + bNode.h / 2
  // When the two Phases are in different lanes the arrow runs along the source's
  // row and turns down close to the target, so the words above it sit on a long
  // straight run rather than across the corner.
  const turn = Math.max(b.x - 26, a.x + a.w + 12)
  const points =
    Math.abs(ay - by) < 0.5
      ? [[a.x + a.w, ay], [b.x, by]]
      : [[a.x + a.w, ay], [turn, ay], [turn, by], [b.x, by]]
  return {
    id: `${a.phase.id}__to__${b.phase.id}`,
    kind: 'sequence',
    lines,
    labelAt: [(a.x + a.w + b.x) / 2, ay],
    from: a.phase.id,
    to: b.phase.id,
    points,
  }
}

/** Out of the decision and on into the next Phase, saying when that Phase is entered. */
function gatewayOnward(g, b, bNode, lines) {
  const gy = g.y + g.h / 2
  const by = bNode.y + bNode.h / 2
  const turn = Math.max(b.x - 26, g.x + g.w + 12)
  const points =
    Math.abs(gy - by) < 0.5
      ? [[g.x + g.w, gy], [b.x, by]]
      : [[g.x + g.w, gy], [turn, gy], [turn, by], [b.x, by]]
  return {
    id: `${g.id}__to__${b.phase.id}`,
    kind: 'sequence',
    lines,
    labelAt: [(g.x + g.w + b.x) / 2, gy],
    from: g.id,
    to: b.phase.id,
    points,
  }
}

/**
 * The other way out of the decision: back one Phase, over the top of everything,
 * because refusing leaves things as they were before the request was made.
 */
function refusalEdge(g, to, label, overhead) {
  const fx = g.x + g.w / 2
  const tx = to.x + to.w / 2
  return {
    id: `${g.id}__refused__${to.phase.id}`,
    kind: 'sequence',
    label,
    from: g.id,
    to: to.phase.id,
    points: [
      [fx, g.y],
      [fx, overhead],
      [tx, overhead],
      [tx, to.y],
    ],
  }
}

/**
 * Where the words carried above an arrow begin, measured from the row they sit
 * on. The picture is drawn from this and the room above is made from it, so the
 * two can never disagree.
 */
export function wordsTop(edge) {
  return edge.labelAt[1] - K.edgeWordsGap - edge.lines.length * K.edgeLine
}

export { K, colour }

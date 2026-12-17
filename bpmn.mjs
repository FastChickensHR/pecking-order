// Writing the same picture as a BPMN 2.0 file.
//
// The picture we draw is our own, and a standard BPMN file is written beside
// it so the drawing can always be checked against the
// notation everyone else reads — open it in any BPMN tool and it is the same
// process, with the same coordinates.
//
// A Phase is a Sub-Process, the party is a second participant reached by
// message flows, a reminder is a non-interrupting boundary timer, and a
// refusal is a conditional flow one Sub-Process back.

const NS = [
  'xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL"',
  'xmlns:bpmndi="http://www.omg.org/spec/BPMN/20100524/DI"',
  'xmlns:dc="http://www.omg.org/spec/DD/20100524/DC"',
  'xmlns:di="http://www.omg.org/spec/DD/20100524/DI"',
  'xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"',
].join(' ')

export function toBpmn(model) {
  const { def } = model
  const processId = `Process_${def.id}`
  const collaborationId = `Collaboration_${def.id}`
  const poolId = `Participant_${def.id}`

  const nodeBox = new Map()
  for (const box of model.boxes) for (const node of box.contents) nodeBox.set(node.id, box.phase.id)

  const inner = new Map(model.boxes.map((b) => [b.phase.id, []]))
  const top = []
  for (const e of model.edges) {
    const a = nodeBox.get(e.from)
    const b = nodeBox.get(e.to)
    if (a && a === b) inner.get(a).push(e)
    else top.push(e)
  }

  const gateways = model.steps.filter((t) => t.gateway).map((t) => t.gateway)
  const gatewayIds = new Set(gateways.map((g) => g.id))
  const reminderNodes = model.nodes.filter((s) => !nodeBox.has(s.id) && !gatewayIds.has(s.id))
  const laneMembers = new Map(def.lanes.map((l) => [l.id, []]))
  for (const box of model.boxes) laneMembers.get(box.lanes[0]).push(box.phase.id)
  for (const g of gateways) laneMembers.get(g.lane).push(g.id)
  for (const s of reminderNodes) if (s.kind !== 'timer') laneMembers.get(s.lane).push(s.id)

  const lines = []
  lines.push('<?xml version="1.0" encoding="UTF-8"?>')
  lines.push(`<bpmn:definitions ${NS} id="Definitions_${def.id}" targetNamespace="${model.settings.targetNamespace}">`)

  lines.push(`  <bpmn:collaboration id="${collaborationId}">`)
  lines.push(`    <bpmn:participant id="${poolId}" name="${esc(def.displayName)}" processRef="${processId}" />`)
  for (const p of model.parties) {
    lines.push(`    <bpmn:participant id="Participant_${p.id}" name="${esc(p.name)}" />`)
  }
  for (const m of model.messages) {
    const source = model.parties.some((p) => p.id === m.from) ? `Participant_${m.from}` : m.from
    const target = model.parties.some((p) => p.id === m.to) ? `Participant_${m.to}` : m.to
    lines.push(`    <bpmn:messageFlow id="Flow_${m.id}" sourceRef="${source}" targetRef="${target}" />`)
  }
  lines.push('  </bpmn:collaboration>')

  lines.push(`  <bpmn:process id="${processId}" isExecutable="false">`)
  lines.push(`    <bpmn:laneSet id="LaneSet_${def.id}">`)
  for (const lane of def.lanes) {
    lines.push(`      <bpmn:lane id="Lane_${lane.id}" name="${esc(lane.displayName)}">`)
    for (const ref of laneMembers.get(lane.id)) lines.push(`        <bpmn:flowNodeRef>${ref}</bpmn:flowNodeRef>`)
    lines.push('      </bpmn:lane>')
  }
  lines.push('    </bpmn:laneSet>')

  for (const box of model.boxes) {
    lines.push(`    <bpmn:subProcess id="${box.phase.id}" name="${esc(box.phase.displayName)}">`)
    for (const node of box.contents) lines.push(...element(node, 6))
    for (const e of inner.get(box.phase.id)) lines.push(...flow(e, 6))
    lines.push('    </bpmn:subProcess>')
  }
  for (const g of gateways) lines.push(...element(g, 4))
  for (const s of reminderNodes) {
    if (s.kind === 'timer') {
      lines.push(`    <bpmn:boundaryEvent id="${s.id}" attachedToRef="${s.attachedTo}" cancelActivity="false">`)
      lines.push('      <bpmn:timerEventDefinition />')
      lines.push('    </bpmn:boundaryEvent>')
    } else {
      lines.push(...element(s, 4))
    }
  }
  for (const e of top) lines.push(...flow(e, 4))
  lines.push('  </bpmn:process>')

  // ---- the drawing, with our own coordinates ------------------------------
  lines.push(`  <bpmndi:BPMNDiagram id="Diagram_${def.id}">`)
  lines.push(`    <bpmndi:BPMNPlane id="Plane_${def.id}" bpmnElement="${collaborationId}">`)
  lines.push(...shape(poolId, model.pool.titleX, model.pool.y, model.pool.x - model.pool.titleX + model.pool.w, model.pool.h, ' isHorizontal="true"'))
  for (const lane of model.lanes) {
    lines.push(...shape(`Lane_${lane.id}`, lane.x, lane.y, lane.w, lane.h, ' isHorizontal="true"'))
  }
  for (const box of model.boxes) {
    lines.push(...shape(box.phase.id, box.x, box.y, box.w, box.h, ' isExpanded="true"'))
    for (const node of box.contents) lines.push(...shape(node.id, node.x, node.y, node.w, node.h))
  }
  for (const g of gateways) lines.push(...shape(g.id, g.x, g.y, g.w, g.h))
  for (const s of reminderNodes) lines.push(...shape(s.id, s.x, s.y, s.w, s.h))
  for (const p of model.parties) lines.push(...shape(`Participant_${p.id}`, p.x, p.y, p.w, p.h, ' isHorizontal="true"'))
  for (const e of [...model.edges]) lines.push(...edge(`Flow_${e.id}`, e.points))
  for (const m of model.messages) lines.push(...edge(`Flow_${m.id}`, m.points))
  lines.push('    </bpmndi:BPMNPlane>')
  lines.push('  </bpmndi:BPMNDiagram>')
  lines.push('</bpmn:definitions>')
  lines.push('')
  return lines.join('\n')
}

// ---------------------------------------------------------------------------

function element(s, indent) {
  const pad = ' '.repeat(indent)
  const name = s.label ? ` name="${esc(s.label)}"` : ''
  if (s.kind === 'start') return [`${pad}<bpmn:startEvent id="${s.id}"${name} />`]
  if (s.kind === 'end') return [`${pad}<bpmn:endEvent id="${s.id}"${name} />`]
  if (s.kind === 'gateway') return [`${pad}<bpmn:exclusiveGateway id="${s.id}"${name} />`]
  if (s.kind === 'clock') {
    return [
      `${pad}<bpmn:intermediateCatchEvent id="${s.id}"${name}>`,
      `${pad}  <bpmn:timerEventDefinition />`,
      `${pad}</bpmn:intermediateCatchEvent>`,
    ]
  }
  const tag = s.kind === 'send' ? 'sendTask' : s.kind === 'receive' ? 'receiveTask' : 'userTask'
  if (!s.loop) return [`${pad}<bpmn:${tag} id="${s.id}"${name} />`]
  return [
    `${pad}<bpmn:${tag} id="${s.id}"${name}>`,
    `${pad}  <bpmn:standardLoopCharacteristics />`,
    `${pad}</bpmn:${tag}>`,
  ]
}

function flow(e, indent) {
  const pad = ' '.repeat(indent)
  const words = e.label ?? (e.lines ? e.lines.join(' ') : null)
  const name = words ? ` name="${esc(words)}"` : ''
  return [`${pad}<bpmn:sequenceFlow id="Flow_${e.id}"${name} sourceRef="${e.from}" targetRef="${e.to}" />`]
}

function shape(id, x, y, w, h, extra = '') {
  return [
    `      <bpmndi:BPMNShape id="Shape_${id}" bpmnElement="${id}"${extra}>`,
    `        <dc:Bounds x="${n(x)}" y="${n(y)}" width="${n(w)}" height="${n(h)}" />`,
    '      </bpmndi:BPMNShape>',
  ]
}

function edge(id, points) {
  return [
    `      <bpmndi:BPMNEdge id="Edge_${id}" bpmnElement="${id}">`,
    ...points.map(([x, y]) => `        <di:waypoint x="${n(x)}" y="${n(y)}" />`),
    '      </bpmndi:BPMNEdge>',
  ]
}

function n(value) {
  return String(Math.round(value * 100) / 100)
}

function esc(s) {
  return String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
}

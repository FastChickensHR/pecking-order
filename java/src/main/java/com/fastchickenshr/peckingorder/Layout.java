package com.fastchickenshr.peckingorder;

import static com.fastchickenshr.peckingorder.Lettering.BODY;
import static com.fastchickenshr.peckingorder.Lettering.BODY_STRONG;
import static com.fastchickenshr.peckingorder.Lettering.DISPLAY;
import static com.fastchickenshr.peckingorder.Lettering.measure;
import static com.fastchickenshr.peckingorder.Lettering.widest;
import static com.fastchickenshr.peckingorder.Lettering.wrap;

import com.fastchickenshr.peckingorder.Definition.Lane;
import com.fastchickenshr.peckingorder.Definition.Named;
import com.fastchickenshr.peckingorder.Definition.Phase;
import com.fastchickenshr.peckingorder.Definition.Reminder;
import com.fastchickenshr.peckingorder.Definition.Source;
import com.fastchickenshr.peckingorder.Definition.Step;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Working out the picture from a process. The process holds no arrows; everything is derived:
 *
 * <ul>
 *   <li>the step that starts a phase is drawn inside the phase before it, after what must be
 *       done first;
 *   <li>a step that can be done again is drawn again as the first work of the phase it started,
 *       with the repeat mark;
 *   <li>something sent to a party is followed by that party's answer arriving, and the line to
 *       that party goes round anything in its way;
 *   <li>a refusal draws a decision after the phase: on one way, and back one phase the other;
 *   <li>a reminder is one clock on the edge of the phase it counts from, however many times it
 *       is sent, and one counting back hangs on the phase before, where the waiting happens;
 *   <li>a phase started by a date arriving has a waiting clock on the way into it;
 *   <li>an ending nobody chose hangs off the work the process was on when it came;
 *   <li>the first phase begins with the start; the last, where nothing is done, sits in the
 *       first lane and holds the end;
 *   <li>every arrow between phases comes from their order, and carries the words the phase it
 *       enters uses to say what is true in it.
 * </ul>
 *
 * <p>Out comes the laid-out process: every box, circle, line and word with its place. This is a
 * line-for-line port of the JavaScript layout that came first, with its arithmetic in the same
 * order; each example's laid-out file, which that layout wrote, holds it to the last digit.
 */
final class Layout {
  private Layout() {}

  static final double MARGIN = 28;
  static final double TITLE_BAR = 30;
  static final double LANE_HEAD = 40;
  static final double LANE_PAD_TOP = 44;
  static final double LANE_PAD_BOTTOM = 16;
  static final double PHASE_PAD_X = 26;
  static final double PHASE_HEADER = 26;
  static final double NODE_GAP = 30;
  static final double PHASE_GAP = 64;
  static final double NODE_MIN_W = 116;
  static final double NODE_MAX_W = 196;
  static final double NODE_WRAP_W = 150;
  static final double LINE_H = 15;
  static final double EVENT = 34;
  static final double GATEWAY = 42;
  static final double GATEWAY_GAP = 22;
  static final double EDGE_WRAP_W = 132;
  static final double REMINDER_GAP = 48;
  static final double STAYING_ROW_GAP = 18;
  static final double OUTCOME_LABEL_LINE = 13;
  static final double EDGE_NAME_PAD = 24;
  static final double EDGE_LINE = 13;
  static final double EDGE_WORDS_GAP = 9;
  static final double HEADROOM = 10;
  static final double OVERHEAD_GAP = 10;
  static final double PARTY_GAP = 50;
  static final double PARTY_H = 54;
  static final double CORNER_GAP = 22;

  /** Something drawn: a piece of work, a start or an end, a clock, a decision. */
  static final class Node {
    String id;
    String kind;
    String label;
    String lane;
    String party;
    String refusal;
    boolean loop;
    boolean staysHere;
    boolean endsHere;
    boolean outcome;
    double x = Double.NaN;
    double y = Double.NaN;
    double w;
    double h;
    List<String> lines;
    List<String> words;
    double labelW;

    Node(String id, String kind, String label, String lane) {
      this.id = id;
      this.kind = kind;
      this.label = label;
      this.lane = lane;
    }

    boolean isEvent() {
      return kind.equals("start") || kind.equals("end") || kind.equals("timer");
    }
  }

  static final class Box {
    final Phase phase;
    final int index;
    final List<Node> contents;
    List<String> lanes;
    double x;
    double y;
    double w;
    double h;

    Box(Phase phase, int index, List<Node> contents) {
      this.phase = phase;
      this.index = index;
      this.contents = contents;
    }
  }

  static final class Gap {
    Box box;
    Box next;
    Box back;
    List<String> lines;
    double labelW;
    String refusal;
    Named waitsFor;
    List<String> dateLines;
    double dateW;
    double gap;
    Node gateway;
    Node clock;
  }

  /** An arrow, or a message line. */
  record Edge(String id, String from, String to, List<double[]> points, String label,
      double[] labelAt, List<String> lines) {}

  record Band(String id, String name, double x, double y, double w, double h) {}

  /** The whole picture, laid out. */
  record LaidOut(String name, double width, double height, String corner, double cornerH,
      Band pool, double titleX, List<Band> lanes, List<Box> boxes, List<Node> nodes,
      List<Edge> edges, List<Edge> messages, List<Band> parties) {}

  private static final class LaneBand {
    final String id;
    final String name;
    final double work;
    double h;
    double y;
    double lift;

    LaneBand(String id, String name, double work, double h) {
      this.id = id;
      this.name = name;
      this.work = work;
      this.h = h;
    }
  }

  private record ReminderNodes(Reminder reminder, Node clock, Node message, Node stop, String label) {}

  static LaidOut of(Definition def, String cornerWords) {
    List<Lane> lanes = def.lanes();
    Map<String, Integer> laneIndex = new HashMap<>();
    for (int i = 0; i < lanes.size(); i++) laneIndex.put(lanes.get(i).id(), i);
    List<Reminder> reminders = def.reminders();

    // ---- what goes inside each phase box, in order
    List<Box> boxes = new ArrayList<>();
    for (int i = 0; i < def.phases().size(); i++) {
      List<Node> contents = contentsOf(def, i);
      Box box = new Box(def.phases().get(i), i, contents);
      Set<String> used = new LinkedHashSet<>();
      for (Node n : contents) used.add(n.lane);
      List<String> sorted = new ArrayList<>(used);
      sorted.sort((a, b) -> laneIndex.get(a) - laneIndex.get(b));
      box.lanes = sorted;
      boxes.add(box);
    }
    for (Box box : boxes) {
      if (box.lanes.isEmpty()) {
        Step entering = box.phase.startsWhen();
        box.lanes = List.of(entering != null ? entering.lane() : lanes.getFirst().id());
      }
    }

    // ---- size every node to its words
    double nodeH = 0;
    for (Box box : boxes) {
      for (Node node : box.contents) {
        if (node.isEvent()) {
          node.w = EVENT;
          node.h = EVENT;
          continue;
        }
        node.lines = wrap(node.label, BODY, Lettering.NODE, NODE_WRAP_W);
        node.w = clamp(widest(node.lines, BODY, Lettering.NODE) + 24, NODE_MIN_W, NODE_MAX_W);
        node.h = Math.max(62, node.lines.size() * LINE_H + 30);
        nodeH = Math.max(nodeH, node.h);
      }
    }
    if (nodeH == 0) nodeH = 62;
    for (Box box : boxes) for (Node node : box.contents) if (!node.isEvent()) node.h = nodeH;

    double outcomeLabelH = 0;
    for (Box box : boxes) {
      for (Node node : box.contents) {
        if (!node.outcome) continue;
        node.words = wrap(node.label, BODY, Lettering.EDGE, EDGE_WRAP_W);
        node.labelW = widest(node.words, BODY, Lettering.EDGE);
        outcomeLabelH = Math.max(outcomeLabelH, node.words.size() * OUTCOME_LABEL_LINE + 8);
      }
    }
    final double stayGap = STAYING_ROW_GAP + outcomeLabelH;

    // ---- lane bands
    Set<String> laneHasReminder = new java.util.HashSet<>();
    for (Reminder r : reminders) laneHasReminder.add(r.lane());
    Set<String> laneHasStayingWork = new java.util.HashSet<>();
    for (Box box : boxes) for (Node n : box.contents) if (n.staysHere) laneHasStayingWork.add(n.lane);
    final double rowH = nodeH;
    List<LaneBand> bands = new ArrayList<>();
    for (Lane lane : lanes) {
      double extra = (laneHasStayingWork.contains(lane.id()) ? stayGap + rowH : 0)
          + (laneHasReminder.contains(lane.id()) ? REMINDER_GAP + rowH : 0);
      double work = LANE_PAD_TOP + rowH + LANE_PAD_BOTTOM + extra;
      double name = measure(lane.name(), BODY_STRONG, Lettering.LANE_NAME, "lane \"" + lane.name() + "\"");
      bands.add(new LaneBand(lane.id(), lane.name(), work, Math.max(work, name + EDGE_NAME_PAD)));
    }

    double titleNeeds = measure(def.name(), DISPLAY, Lettering.PROCESS_NAME,
        "the process name \"" + def.name() + "\"") + EDGE_NAME_PAD;
    double total = 0;
    for (LaneBand band : bands) total = total + band.h;
    double shortBy = titleNeeds - total;
    if (shortBy > 0) for (LaneBand band : bands) band.h += shortBy / bands.size();

    double y = MARGIN;
    for (LaneBand band : bands) {
      band.y = y;
      band.lift = (band.h - band.work) / 2;
      y += band.h;
    }
    double[] poolY = {MARGIN};
    final double poolH = y - poolY[0];

    Rows rows = new Rows(bands, laneIndex, rowH, stayGap, laneHasStayingWork);

    // ---- what each gap between phases carries
    List<Gap> steps = new ArrayList<>();
    for (int i = 0; i + 1 < boxes.size(); i++) {
      Box box = boxes.get(i);
      Phase next = def.phases().get(i + 1);
      Gap g = new Gap();
      g.box = box;
      g.next = boxes.get(i + 1);
      g.lines = wrap(next.means(), BODY, Lettering.EDGE, EDGE_WRAP_W);
      g.refusal = next.startsWhen() != null ? next.startsWhen().refusal() : null;
      g.back = g.refusal != null ? boxes.get(i - 1) : null;
      g.labelW = widest(g.lines, BODY, Lettering.EDGE);
      g.dateLines = next.startsOn() != null
          ? wrap(next.startsOn().name(), BODY, Lettering.EDGE, EDGE_WRAP_W)
          : List.of();
      g.dateW = widest(g.dateLines, BODY, Lettering.EDGE);
      g.waitsFor = next.startsOn();
      g.gap = (g.refusal != null ? GATEWAY_GAP + GATEWAY : 0)
          + (next.startsOn() != null ? GATEWAY_GAP + Math.max(EVENT, g.dateW) : 0)
          + Math.max(PHASE_GAP, g.labelW + 40);
      steps.add(g);
    }

    double wordsMin = Double.POSITIVE_INFINITY;
    for (Gap g : steps) {
      double ay = rows.rowTop(anchorOf(g.box, lastOf(g.box), rows).lane) + rowH / 2;
      wordsMin = Math.min(wordsMin, wordsTop(ay, g.lines));
    }
    boolean anyRefusal = steps.stream().anyMatch(g -> g.refusal != null);
    double headroom = Math.max(0, HEADROOM - Math.min(wordsMin, overhead(poolY[0], anyRefusal, wordsMin)));
    if (headroom > 0) {
      for (LaneBand band : bands) band.y += headroom;
      poolY[0] += headroom;
      wordsMin += headroom;
    }
    double overheadY = overhead(poolY[0], anyRefusal, wordsMin);

    // ---- reminders, grouped by the phase they hang on
    Map<String, List<Reminder>> byAnchor = new LinkedHashMap<>();
    List<String> phaseOrder = def.phases().stream().map(Phase::id).toList();
    for (Reminder r : reminders) {
      String on = r.beforeItStarts() ? phaseOrder.get(phaseOrder.indexOf(r.phase()) - 1) : r.phase();
      byAnchor.computeIfAbsent(on, k -> new ArrayList<>()).add(r);
    }

    // ---- place the phase boxes left to right
    double poolX = MARGIN + TITLE_BAR;
    List<ReminderNodes> reminderNodes = new ArrayList<>();
    double reminderRight = 0;
    double x = poolX + LANE_HEAD + PHASE_PAD_X;
    for (Box box : boxes) {
      List<String> used = box.lanes;
      List<Node> chain = chainOf(box);
      List<Node> staying = box.contents.stream().filter(n -> n.staysHere && !n.outcome).toList();
      List<Node> endings = box.contents.stream().filter(n -> n.outcome).toList();
      double chainW = rowWidth(chain);
      double endingsW = 0;
      if (!endings.isEmpty()) {
        double slots = 0;
        for (Node n : endings) slots = slots + slotOf(n);
        endingsW = NODE_GAP + slots + NODE_GAP * (endings.size() - 1);
      }
      double nameW = box.contents.isEmpty() ? measure(box.phase.name(), DISPLAY, Lettering.PHASE_NAME,
          "the Phase \"" + box.phase.name() + "\"") + 28 : 0;
      box.w = Math.max(Math.max(chainW + endingsW, rowWidth(staying)), nameW) + PHASE_PAD_X * 2;
      box.x = x;
      box.y = rows.rowTop(used.getFirst()) - PHASE_HEADER - 12;
      Set<String> stayingLanes = new java.util.HashSet<>();
      for (Node n : staying) stayingLanes.add(n.lane);
      for (Node n : endings) stayingLanes.add(n.lane);
      double bottom = Double.NEGATIVE_INFINITY;
      for (String laneId : used) {
        double b = (stayingLanes.contains(laneId) ? rows.stayingTop(laneId) : rows.rowTop(laneId)) + rowH;
        bottom = Math.max(bottom, b);
      }
      box.h = bottom + 12 - box.y;
      double nx = box.x + PHASE_PAD_X;
      for (Node node : chain) {
        node.x = nx;
        node.y = rows.rowTop(node.lane) + (rowH - node.h) / 2;
        nx += node.w + NODE_GAP;
      }
      double sx = box.x + PHASE_PAD_X;
      for (Node node : staying) {
        node.x = sx;
        node.y = rows.stayingTop(node.lane) + (rowH - node.h) / 2;
        sx += node.w + NODE_GAP;
      }
      double ex = box.x + PHASE_PAD_X + chainW + NODE_GAP;
      for (Node node : endings) {
        double slot = slotOf(node);
        node.x = ex + (slot - node.w) / 2;
        node.y = rows.stayingTop(node.lane) + (rowH - node.h) / 2;
        ex += slot + NODE_GAP;
      }
      Gap step = box.index < steps.size() ? steps.get(box.index) : null;
      if (step != null && step.waitsFor != null) {
        Node anchor = anchorOf(box, lastOf(box), rows);
        double slot = Math.max(EVENT, step.dateW);
        Node clock = new Node(step.waitsFor.id(), "clock", step.waitsFor.name(), anchor.lane);
        clock.lines = step.dateLines;
        clock.x = box.x + box.w + GATEWAY_GAP + (slot - EVENT) / 2;
        clock.y = anchor.y + anchor.h / 2 - EVENT / 2;
        clock.w = EVENT;
        clock.h = EVENT;
        step.clock = clock;
      }
      if (step != null && step.refusal != null) {
        Node anchor = anchorOf(box, lastOf(box), rows);
        Node gw = new Node(box.phase.id() + "__decision", "gateway", "", anchor.lane);
        gw.x = box.x + box.w + GATEWAY_GAP;
        gw.y = anchor.y + anchor.h / 2 - GATEWAY / 2;
        gw.w = GATEWAY;
        gw.h = GATEWAY;
        step.gateway = gw;
      }
      x += box.w + (step != null ? step.gap : PHASE_GAP);
      List<Reminder> hanging = byAnchor.getOrDefault(box.phase.id(), List.of());
      for (int n = 0; n < hanging.size(); n++) {
        Reminder reminder = hanging.get(n);
        double cx = clockX(box, n);
        double laneTop = rows.stayingBottom(reminder.lane()) + REMINDER_GAP;
        Node clock = new Node(reminder.id() + "__clock", "timer", "", reminder.lane());
        clock.x = cx - EVENT / 2;
        clock.y = box.y + box.h - EVENT / 2;
        clock.w = EVENT;
        clock.h = EVENT;
        String label = escalationLabel(reminder, def);
        Node message = new Node(reminder.id() + "__message", "send",
            "Remind " + lowerLead(laneName(lanes, reminder.lane())), reminder.lane());
        message.x = cx + 34;
        message.y = laneTop;
        message.h = rowH;
        message.lines = wrap(message.label, BODY, Lettering.NODE, NODE_WRAP_W);
        message.w = clamp(widest(message.lines, BODY, Lettering.NODE) + 24, NODE_MIN_W, NODE_MAX_W);
        Node stop = new Node(reminder.id() + "__end", "end", "", reminder.lane());
        stop.x = message.x + message.w + NODE_GAP;
        stop.y = laneTop + (rowH - EVENT) / 2;
        stop.w = EVENT;
        stop.h = EVENT;
        reminderNodes.add(new ReminderNodes(reminder, clock, message, stop, label));
        double right = Math.max(stop.x + stop.w, cx + 8 + measure(label, BODY, Lettering.EDGE, label));
        reminderRight = Math.max(reminderRight, right);
        x = Math.max(x, right + PHASE_GAP);
      }
    }
    double contentRight = Math.max(x - PHASE_GAP, reminderRight) + PHASE_PAD_X;
    double poolW = contentRight - poolX;

    // ---- the parties' boxes beneath the lanes
    double partyY = poolY[0] + poolH + PARTY_GAP;
    List<Band> partyBoxes = new ArrayList<>();
    for (int i = 0; i < def.parties().size(); i++) {
      var p = def.parties().get(i);
      partyBoxes.add(new Band(p.id(), p.name(), poolX, partyY + i * (PARTY_H + 16), poolW, PARTY_H));
    }

    // ---- arrows
    List<Edge> edges = new ArrayList<>();
    List<Edge> messages = new ArrayList<>();
    for (Box box : boxes) {
      List<Node> chain = chainOf(box);
      for (int i = 0; i + 1 < chain.size(); i++) edges.add(link(chain.get(i), chain.get(i + 1), null));
      for (Node node : box.contents) {
        if (!node.endsHere) continue;
        Node end = box.contents.stream().filter(n -> n.id.equals(node.id + "__end")).findFirst().orElseThrow();
        edges.add(link(node, end, null));
      }
      for (Node node : box.contents) {
        if (node.outcome) edges.add(outcomeEdge(anchorOf(box, lastOf(box), rows), node));
      }
    }
    for (Gap step : steps) {
      Box a = step.box;
      Box b = step.next;
      if (step.clock != null) {
        Node c = step.clock;
        edges.add(new Edge(a.phase.id() + "__to__" + c.id, a.phase.id(), c.id,
            List.of(pt(a.x + a.w, c.y + c.h / 2), pt(c.x, c.y + c.h / 2)), null, null, null));
        edges.add(gatewayOnward(c, b, anchorOf(b, firstOf(b), rows), step.lines));
        continue;
      }
      if (step.gateway == null) {
        edges.add(linkBoxes(a, b, anchorOf(a, lastOf(a), rows), anchorOf(b, firstOf(b), rows), step.lines));
        continue;
      }
      Node g = step.gateway;
      edges.add(new Edge(a.phase.id() + "__to__" + g.id, a.phase.id(), g.id,
          List.of(pt(a.x + a.w, g.y + g.h / 2), pt(g.x, g.y + g.h / 2)), null, null, null));
      edges.add(gatewayOnward(g, b, anchorOf(b, firstOf(b), rows), step.lines));
      edges.add(refusalEdge(g, step.back, step.refusal, overheadY));
    }
    for (ReminderNodes r : reminderNodes) {
      Node clock = r.clock();
      Node message = r.message();
      edges.add(new Edge(clock.id + "__to__" + message.id, clock.id, message.id,
          List.of(pt(clock.x + clock.w / 2, clock.y + clock.h),
              pt(clock.x + clock.w / 2, message.y + message.h / 2),
              pt(message.x, message.y + message.h / 2)),
          r.label(), pt(clock.x + clock.w / 2 + 8, message.y - 9), null));
      edges.add(link(message, r.stop(), null));
    }
    for (Box box : boxes) {
      for (Node node : box.contents) {
        if (node.party == null) continue;
        Band party = partyBoxes.stream().filter(p -> p.id().equals(node.party)).findFirst().orElseThrow();
        List<double[]> down = messageDrop(box, node, party, rows.stayingTop(node.lane));
        if (node.kind.equals("send")) {
          messages.add(new Edge(node.id + "__to__" + party.id(), node.id, party.id(), down, null, null, null));
        } else {
          messages.add(new Edge(party.id() + "__to__" + node.id, party.id(), node.id, down.reversed(), null, null, null));
        }
      }
    }

    List<Node> nodes = new ArrayList<>();
    for (Box box : boxes) nodes.addAll(box.contents);
    for (Gap s : steps) if (s.gateway != null) nodes.add(s.gateway);
    for (Gap s : steps) if (s.clock != null) nodes.add(s.clock);
    for (ReminderNodes r : reminderNodes) {
      nodes.add(r.clock());
      nodes.add(r.message());
      nodes.add(r.stop());
    }
    String corner = def.source().kind() == Source.Kind.WRITTEN_BY_HAND
        ? cornerWords + (def.source().asOf() != null ? ", as of " + def.source().asOf() : "")
        : null;
    double cornerH = corner != null ? CORNER_GAP : 0;

    double height = (partyBoxes.isEmpty() ? poolY[0] + poolH : partyBoxes.getLast().y())
        + (partyBoxes.isEmpty() ? 0 : PARTY_H) + MARGIN;
    List<Band> laneBands = new ArrayList<>();
    for (LaneBand band : bands) laneBands.add(new Band(band.id, band.name, poolX, band.y, poolW, band.h));
    return new LaidOut(def.name(), poolX + poolW + MARGIN, height, corner, cornerH,
        new Band(null, def.name(), poolX, poolY[0], poolW, poolH), MARGIN, laneBands, boxes, nodes,
        edges, messages, partyBoxes);
  }

  /** Where each lane's rows of work sit. */
  private record Rows(List<LaneBand> bands, Map<String, Integer> laneIndex, double rowH,
      double stayGap, Set<String> laneHasStayingWork) {
    double rowTop(String laneId) {
      LaneBand band = bands.get(laneIndex.get(laneId));
      return band.y + LANE_PAD_TOP + band.lift;
    }

    double stayingTop(String laneId) {
      return rowTop(laneId) + rowH + stayGap;
    }

    double stayingBottom(String laneId) {
      return laneHasStayingWork.contains(laneId) ? stayingTop(laneId) + rowH : rowTop(laneId) + rowH;
    }
  }

  private static double overhead(double top, boolean anyRefusal, double wordsMin) {
    return anyRefusal ? Math.min(top + 12, wordsMin - OVERHEAD_GAP) : top + 12;
  }

  /** Where the words above an arrow begin, from the height of the row they sit on. */
  static double wordsTop(double rowY, List<String> lines) {
    return rowY - EDGE_WORDS_GAP - lines.size() * EDGE_LINE;
  }

  private static List<Node> contentsOf(Definition def, int i) {
    Phase phase = def.phases().get(i);
    Phase next = i + 1 < def.phases().size() ? def.phases().get(i + 1) : null;
    List<Node> out = new ArrayList<>();
    String firstLane = def.lanes().getFirst().id();

    if (i == 0) {
      String lane = next != null && next.startsWhen() != null ? next.startsWhen().lane() : firstLane;
      out.add(new Node(phase.id() + "__start", "start", "", lane));
    }
    Step entering = phase.startsWhen();
    if (entering != null && entering.canRepeat()) {
      Node again = new Node(entering.id() + "__again", shapeOf(entering.kind()), entering.name(), entering.lane());
      again.party = entering.party();
      again.loop = true;
      out.add(again);
    }
    if (entering != null && entering.kind() == Step.Kind.SEND_TO) {
      var party = def.parties().stream().filter(p -> p.id().equals(entering.party())).findFirst().orElseThrow();
      Node answer = new Node(entering.id() + "__answer", "receive", party.name() + "'s answer", entering.lane());
      answer.party = party.id();
      out.add(answer);
    }
    if (next != null && next.startsOn() == null) {
      Step action = next.startsWhen();
      for (Named item : action.first()) out.add(new Node(item.id(), "task", item.name(), action.lane()));
      Node step = new Node(action.id(), shapeOf(action.kind()), action.name(), action.lane());
      step.party = action.party();
      step.refusal = action.refusal();
      out.add(step);
    } else if (next == null) {
      out.add(new Node(phase.id() + "__end", "end", "", firstLane));
    }
    for (Step work : phase.also()) {
      Node n = new Node(work.id(), shapeOf(work.kind()), work.name(), work.lane());
      n.party = work.party();
      n.staysHere = true;
      out.add(n);
    }
    for (Step work : phase.stopWhen()) {
      Node n = new Node(work.id(), shapeOf(work.kind()), work.name(), work.lane());
      n.party = work.party();
      n.staysHere = true;
      n.endsHere = true;
      out.add(n);
      Node end = new Node(work.id() + "__end", "end", "", work.lane());
      end.staysHere = true;
      out.add(end);
    }
    Node standing = null;
    for (Node n : out) if (!n.staysHere) standing = n;
    for (Named outcome : phase.canEndWith()) {
      Node n = new Node(outcome.id(), "end", outcome.name(), standing.lane);
      n.staysHere = true;
      n.outcome = true;
      out.add(n);
    }
    return out;
  }

  /**
   * The line from a piece of work down to the party it speaks to: straight down when the way is
   * clear; otherwise it turns between the two rows, crosses to the nearest clear place, and goes
   * down from there.
   */
  private static List<double[]> messageDrop(Box box, Node node, Band party, double stayingTop) {
    double cx = node.x + node.w / 2;
    double top = node.y + node.h;
    List<Node> below = box.contents.stream().filter(o -> o != node && o.y >= top).toList();
    java.util.function.DoublePredicate clear =
        x -> below.stream().allMatch(o -> x < o.x - 8 || x > o.x + o.w + 8);
    if (below.isEmpty() || clear.test(cx)) return List.of(pt(cx, top), pt(cx, party.y()));
    double turn = (top + stayingTop) / 2;
    double left = box.x + 10;
    double right = box.x + box.w - 10;
    Double found = null;
    for (double step = 2; step <= box.w && found == null; step += 2) {
      for (double x : new double[] {cx - step, cx + step}) {
        if (x >= left && x <= right && clear.test(x)) {
          found = x;
          break;
        }
      }
    }
    double exit = found != null ? found : box.x + box.w + PHASE_GAP / 2;
    return List.of(pt(cx, top), pt(cx, turn), pt(exit, turn), pt(exit, party.y()));
  }

  private static double slotOf(Node node) {
    return Math.max(node.w, node.labelW);
  }

  private static Edge outcomeEdge(Node from, Node to) {
    double ay = from.y + from.h / 2;
    double cx = to.x + to.w / 2;
    return new Edge(from.id + "__to__" + to.id, from.id, to.id,
        List.of(pt(from.x + from.w, ay), pt(cx, ay), pt(cx, to.y)), null, pt(cx, to.y - 6), to.words);
  }

  private static String shapeOf(Step.Kind kind) {
    return switch (kind) {
      case SEND_TO -> "send";
      case HEAR_FROM -> "receive";
      case DO -> "task";
    };
  }

  /** Where a phase's clock sits on its bottom edge: in the widest gap between the work inside it. */
  private static double clockX(Box box, int nth) {
    record Space(double mid, double width) {}
    List<Space> gaps = new ArrayList<>();
    for (int i = 0; i + 1 < box.contents.size(); i++) {
      Node a = box.contents.get(i);
      Node b = box.contents.get(i + 1);
      gaps.add(new Space((a.x + a.w + b.x) / 2, b.x - a.x - a.w));
    }
    gaps.sort((p, q) -> {
      double d = q.width() - p.width();
      if (d != 0 && !Double.isNaN(d)) return d > 0 ? 1 : -1;
      double m = p.mid() - q.mid();
      return m != 0 && !Double.isNaN(m) ? (m > 0 ? 1 : -1) : 0;
    });
    Space chosen = nth < gaps.size() ? gaps.get(nth) : gaps.isEmpty() ? null : gaps.getFirst();
    return chosen != null ? chosen.mid() : box.x + box.w / 2;
  }

  private static double clamp(double v, double lo, double hi) {
    return Math.max(lo, Math.min(hi, v));
  }

  private static String laneName(List<Lane> lanes, String id) {
    return lanes.stream().filter(l -> l.id().equals(id)).findFirst().orElseThrow().name();
  }

  private static String lowerLead(String name) {
    return name.matches("^(The|A|An) [\\s\\S]*")
        ? Character.toLowerCase(name.charAt(0)) + name.substring(1)
        : name;
  }

  private static String escalationLabel(Reminder reminder, Definition def) {
    int n = reminder.times();
    String counting = reminder.beforeItStarts()
        ? reminder.name() + ", counting back to "
            + def.phases().stream().filter(p -> p.id().equals(reminder.phase())).findFirst().orElseThrow().name()
        : reminder.name();
    if (n <= 1) return counting;
    List<String> ordinals = List.of("1st", "2nd", "3rd", "4th", "5th", "6th", "7th", "8th", "9th");
    return counting + ": " + String.join(", ", ordinals.subList(0, Math.min(n, ordinals.size()))) + " reminder";
  }

  private static double rowWidth(List<Node> nodes) {
    if (nodes.isEmpty()) return 0;
    double w = 0;
    for (Node n : nodes) w = w + n.w;
    return w + NODE_GAP * (nodes.size() - 1);
  }

  /** Where an arrow leaves or reaches a phase: the work at that end, or the row the phase sits on. */
  private static Node anchorOf(Box box, Node node, Rows rows) {
    if (node != null) return node;
    Node row = new Node(null, "row", "", box.lanes.getFirst());
    row.y = rows.rowTop(box.lanes.getFirst());
    row.h = rows.rowH();
    return row;
  }

  private static List<Node> chainOf(Box box) {
    return box.contents.stream().filter(n -> !n.staysHere).toList();
  }

  private static Node firstOf(Box box) {
    List<Node> chain = chainOf(box);
    return chain.isEmpty() ? null : chain.getFirst();
  }

  private static Node lastOf(Box box) {
    List<Node> chain = chainOf(box);
    return chain.isEmpty() ? null : chain.getLast();
  }

  private static Edge link(Node a, Node b, String label) {
    double ay = a.y + a.h / 2;
    double by = b.y + b.h / 2;
    List<double[]> points = Math.abs(ay - by) < 0.5
        ? List.of(pt(a.x + a.w, ay), pt(b.x, by))
        : List.of(pt(a.x + a.w, ay), pt(a.x + a.w + (b.x - a.x - a.w) / 2, ay),
            pt(a.x + a.w + (b.x - a.x - a.w) / 2, by), pt(b.x, by));
    return new Edge(a.id + "__to__" + b.id, a.id, b.id, points, label, null, null);
  }

  private static Edge linkBoxes(Box a, Box b, Node aNode, Node bNode, List<String> lines) {
    double ay = aNode.y + aNode.h / 2;
    double by = bNode.y + bNode.h / 2;
    double turn = Math.max(b.x - 26, a.x + a.w + 12);
    List<double[]> points = Math.abs(ay - by) < 0.5
        ? List.of(pt(a.x + a.w, ay), pt(b.x, by))
        : List.of(pt(a.x + a.w, ay), pt(turn, ay), pt(turn, by), pt(b.x, by));
    return new Edge(a.phase.id() + "__to__" + b.phase.id(), a.phase.id(), b.phase.id(), points, null,
        pt((a.x + a.w + b.x) / 2, ay), lines);
  }

  private static Edge gatewayOnward(Node g, Box b, Node bNode, List<String> lines) {
    double gy = g.y + g.h / 2;
    double by = bNode.y + bNode.h / 2;
    double turn = Math.max(b.x - 26, g.x + g.w + 12);
    List<double[]> points = Math.abs(gy - by) < 0.5
        ? List.of(pt(g.x + g.w, gy), pt(b.x, by))
        : List.of(pt(g.x + g.w, gy), pt(turn, gy), pt(turn, by), pt(b.x, by));
    return new Edge(g.id + "__to__" + b.phase.id(), g.id, b.phase.id(), points, null,
        pt((g.x + g.w + b.x) / 2, gy), lines);
  }

  private static Edge refusalEdge(Node g, Box to, String label, double overhead) {
    double fx = g.x + g.w / 2;
    double tx = to.x + to.w / 2;
    return new Edge(g.id + "__refused__" + to.phase.id(), g.id, to.phase.id(),
        List.of(pt(fx, g.y), pt(fx, overhead), pt(tx, overhead), pt(tx, to.y)), label, null, null);
  }

  private static double[] pt(double x, double y) {
    return new double[] {x, y};
  }

  // ---------------------------------------------------------------- the file

  /** The laid-out process as its file: version 1, described by docs/laid-out-process.schema.json. */
  static String file(LaidOut m) {
    Map<String, Object> top = new LinkedHashMap<>();
    top.put("version", 1);
    top.put("name", m.name());
    top.put("width", m.width());
    top.put("height", m.height());
    if (m.corner() == null) {
      top.put("corner", null);
    } else {
      Map<String, Object> corner = new LinkedHashMap<>();
      corner.put("words", m.corner());
      corner.put("w", measure(m.corner(), BODY, Lettering.CORNER));
      corner.put("h", m.cornerH());
      top.put("corner", corner);
    }
    Map<String, Object> pool = new LinkedHashMap<>();
    pool.put("name", m.pool().name());
    pool.put("x", m.pool().x());
    pool.put("y", m.pool().y());
    pool.put("w", m.pool().w());
    pool.put("h", m.pool().h());
    pool.put("titleX", m.titleX());
    top.put("pool", pool);
    top.put("lanes", m.lanes().stream().map(Layout::band).toList());
    top.put("phases", m.boxes().stream()
        .map(b -> band(new Band(b.phase.id(), b.phase.name(), b.x, b.y, b.w, b.h))).toList());
    List<Object> nodes = new ArrayList<>();
    for (Node s : m.nodes()) {
      Map<String, Object> n = new LinkedHashMap<>();
      n.put("id", s.id);
      n.put("kind", s.kind);
      n.put("x", s.x);
      n.put("y", s.y);
      n.put("w", s.w);
      n.put("h", s.h);
      if (s.lines != null) n.put("lines", s.lines);
      if (s.loop) n.put("loop", true);
      if (s.outcome) n.put("outcome", true);
      nodes.add(n);
    }
    top.put("nodes", nodes);
    List<Object> edges = new ArrayList<>();
    for (Edge e : m.edges()) {
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("id", e.id());
      out.put("from", e.from());
      out.put("to", e.to());
      out.put("points", points(e.points()));
      if (e.lines() != null) {
        out.put("lines", e.lines());
        out.put("linesW", widest(e.lines(), BODY, Lettering.EDGE));
        out.put("linesAt", List.of(e.labelAt()[0], wordsTop(e.labelAt()[1], e.lines())));
      } else if (e.label() != null && !e.label().isEmpty()) {
        out.put("label", e.label());
        out.put("labelW", measure(e.label(), BODY, Lettering.EDGE));
        if (e.labelAt() != null) out.put("labelAt", List.of(e.labelAt()[0], e.labelAt()[1]));
      }
      edges.add(out);
    }
    top.put("edges", edges);
    List<Object> messages = new ArrayList<>();
    for (Edge e : m.messages()) {
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("id", e.id());
      out.put("from", e.from());
      out.put("to", e.to());
      out.put("points", points(e.points()));
      messages.add(out);
    }
    top.put("messages", messages);
    top.put("parties", m.parties().stream().map(Layout::band).toList());
    return Json.write(top);
  }

  private static Map<String, Object> band(Band b) {
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("id", b.id());
    out.put("name", b.name());
    out.put("x", b.x());
    out.put("y", b.y());
    out.put("w", b.w());
    out.put("h", b.h());
    return out;
  }

  private static List<Object> points(List<double[]> points) {
    return points.stream().map(p -> (Object) List.of(p[0], p[1])).toList();
  }
}

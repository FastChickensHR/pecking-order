package com.fastchickenshr.peckingorder;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * The command for a folder of processes, the Java half: it reads and checks every process
 * there, fills in each entry's Steps and Reminders, and writes each laid-out process for the
 * drawing to draw.
 *
 * <pre>
 * java -jar pecking-order.jar &lt;folder&gt; --laid-out &lt;folder&gt;     lay out, and write what changed
 *     --check             say which entries are stale and fail, writing none of them
 *     --only &lt;name&gt;       one process
 *     --settings &lt;file&gt;   the catalogue's own words
 * </pre>
 *
 * <p>The pictures are drawn from the laid-out files by the TypeScript half,
 * {@code pecking-order-draw}.
 */
public final class Command {
  private Command() {}

  static final Set<String> SETTINGS = Set.of("cornerWords", "entryTemplate", "colour");

  public static void main(String[] args) {
    System.exit(run(args, System.out, System.err));
  }

  /** Runs the command; the answer is what it exits with: 0 when all is well, 1 when not, 2 when asked wrongly. */
  static int run(String[] args, PrintStream out, PrintStream err) {
    String folder = null;
    String laidOut = null;
    String only = null;
    String settingsFile = null;
    boolean check = false;
    for (int i = 0; i < args.length; i++) {
      String a = args[i];
      switch (a) {
        case "--check" -> check = true;
        case "--laid-out", "--only", "--settings" -> {
          if (i + 1 >= args.length) return usage(err, a + " needs a value after it");
          String v = args[++i];
          if (a.equals("--laid-out")) laidOut = v;
          else if (a.equals("--only")) only = v;
          else settingsFile = v;
        }
        case "--help", "-h" -> {
          usage(out, null);
          return 0;
        }
        default -> {
          if (a.startsWith("-") && !a.equals("-")) return usage(err, "there is no option " + a);
          if (folder != null) return usage(err, "name one folder of processes");
          folder = a;
        }
      }
    }
    if (folder == null) return usage(err, "name the folder of processes");
    if (laidOut == null) return usage(err, "name the folder to write the laid-out processes into, with --laid-out");
    try {
      return lay(Path.of(folder), Path.of(laidOut), only, settingsFile, check, out, err);
    } catch (Refused e) {
      err.println(e.getMessage());
      return 1;
    } catch (IOException e) {
      err.println(e instanceof NoSuchFileException ? e.getMessage() + ": there is no such file or folder" : e.toString());
      return 1;
    }
  }

  private static int usage(PrintStream to, String wrong) {
    if (wrong != null) to.println("pecking-order: " + wrong + ".");
    to.println("Use: java -jar pecking-order.jar <folder> --laid-out <folder> [--check] [--only <name>] [--settings <file>]");
    return wrong == null ? 0 : 2;
  }

  /** Something the command will not go on from, said in words. */
  static final class Refused extends Exception {
    Refused(String message) {
      super(message);
    }
  }

  private static int lay(Path folder, Path laidOut, String only, String settingsFile, boolean check,
      PrintStream out, PrintStream err) throws IOException, Refused {
    Settings settings = Settings.read(settingsFile);
    Map<String, Path> processes = processesIn(folder, only);
    if (processes.isEmpty()) {
      err.println(only != null ? "There is no process " + only + " in " + folder + "." : "No processes found in " + folder + ".");
      return 1;
    }
    Files.createDirectories(laidOut);
    List<String> written = new ArrayList<>();
    List<String> stale = new ArrayList<>();
    List<String> refused = new ArrayList<>();
    for (Map.Entry<String, Path> p : processes.entrySet()) {
      String name = p.getKey();
      Path file = p.getValue();
      Definition d;
      try {
        d = Peck.read(file);
        // Kept in both forms, the two must say the same thing; Peck is the one read.
        Path json = folder.resolve(name + ".json");
        if (file.toString().endsWith(".peck") && Files.exists(json)
            && !Peck.toJson(Peck.read(json)).equals(Peck.toJson(d))) {
          refused.add(file + " and " + json + " say different things. Keep one, or write the JSON again from the Peck.");
          continue;
        }
      } catch (NotDrawableException e) {
        refused.add(e.getMessage());
        continue;
      }
      String laidOutText;
      try {
        laidOutText = Peck.layOut(d, settings.cornerWords());
      } catch (IllegalArgumentException e) {
        refused.add(file + ": " + e.getMessage());
        continue;
      }
      Path entry = folder.resolve(name + ".md");
      if (!Files.exists(entry)) {
        String from = settings.entryTemplate().isEmpty() ? "" : " Copy " + settings.entryTemplate() + " to " + name + ".md first.";
        refused.add(file + " has no entry beside it." + from);
        continue;
      }
      String markdown = Files.readString(entry, StandardCharsets.UTF_8);
      String filled;
      try {
        filled = Peck.fillEntry(markdown, d, file.getFileName().toString(), entry.toString(), settings.entryTemplate());
      } catch (IllegalArgumentException e) {
        refused.add(e.getMessage());
        continue;
      }
      writeIfChanged(laidOut.resolve(name + ".json"), laidOutText);
      if (!filled.equals(markdown)) {
        if (check) stale.add(entry.toString());
        else {
          Files.writeString(entry, filled, StandardCharsets.UTF_8);
          written.add(entry.toString());
        }
      }
    }
    if (!refused.isEmpty()) {
      err.println("These processes cannot be drawn honestly:");
      for (String r : refused) err.println(r.indent(2).stripTrailing());
      return 1;
    }
    String count = processes.size() + (processes.size() == 1 ? " process" : " processes");
    if (check) {
      if (stale.isEmpty()) {
        out.println("Every entry is up to date (" + count + "); laid out in " + laidOut + ".");
        return 0;
      }
      err.println("These entries no longer match the process they are written from:");
      for (String s : stale) err.println("  " + s);
      err.println("\nRun the command again without --check and commit what is written.");
      return 1;
    }
    out.println("Laid out " + count + " in " + laidOut + ".");
    if (written.isEmpty()) out.println("No entry changed.");
    for (String w : written) out.println("  wrote " + w);
    return 0;
  }

  /** Every process in the folder by name, from its .peck file, or its .json file when it has no Peck. */
  static Map<String, Path> processesIn(Path folder, String only) throws IOException, Refused {
    if (!Files.isDirectory(folder)) throw new Refused(folder + " is not a folder.");
    Map<String, Path> byName = new TreeMap<>();
    try (Stream<Path> files = Files.list(folder)) {
      for (Path f : files.sorted().toList()) {
        String n = f.getFileName().toString();
        if (!Files.isRegularFile(f) || !(n.endsWith(".peck") || n.endsWith(".json"))) continue;
        String name = n.substring(0, n.lastIndexOf('.'));
        if (only != null && !only.equals(name)) continue;
        if (n.endsWith(".peck") || !byName.containsKey(name)) byName.put(name, f);
      }
    }
    return byName;
  }

  private static void writeIfChanged(Path file, String text) throws IOException {
    if (Files.exists(file) && Files.readString(file, StandardCharsets.UTF_8).equals(text)) return;
    Files.writeString(file, text, StandardCharsets.UTF_8);
  }

  /** The few things a catalogue says about itself. The drawing reads {@code colour}. */
  record Settings(String cornerWords, String entryTemplate) {
    static Settings read(String file) throws IOException, Refused {
      if (file == null) return new Settings(Peck.CORNER_WORDS, "");
      Object read;
      try {
        read = Json.read(Files.readString(Path.of(file), StandardCharsets.UTF_8));
      } catch (Json.Unreadable e) {
        throw new Refused(file + ": not readable as settings, line " + e.line + ": " + e.getMessage());
      }
      if (!(read instanceof Json.Obj s)) throw new Refused(file + ": settings are a JSON object, in { }");
      List<String> unknown = s.keySet().stream().filter(k -> !SETTINGS.contains(k)).toList();
      if (unknown.contains("targetNamespace")) {
        throw new Refused(file + ": \"targetNamespace\" named the BPMN files' namespace, and Pecking Order no longer writes BPMN files. Take it out.");
      }
      if (!unknown.isEmpty()) {
        throw new Refused(file + ": unknown setting" + (unknown.size() > 1 ? "s" : "") + ": " + String.join(", ", unknown));
      }
      for (String key : List.of("cornerWords", "entryTemplate")) {
        if (s.containsKey(key) && !(s.get(key) instanceof String)) throw new Refused(file + ": \"" + key + "\" should be words, in quotes");
      }
      if (s.containsKey("colour") && !(s.get("colour") instanceof Json.Obj)) {
        throw new Refused(file + ": \"colour\" names colours by name, in { }");
      }
      return new Settings((String) s.getOrDefault("cornerWords", Peck.CORNER_WORDS),
          (String) s.getOrDefault("entryTemplate", ""));
    }
  }
}

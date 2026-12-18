package com.fastchickenshr.peckingorder;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A small JSON reader and writer, so the library needs nothing outside the JDK.
 *
 * <p>Reading gives {@link Obj} for objects (keys in file order, with the line the object
 * starts on), {@link List}, {@link String}, {@link Long} or {@link Double}, {@link Boolean} and
 * {@code null}. Writing gives exactly what JavaScript's {@code JSON.stringify(value, null, 2)}
 * gives, so files written by either side are the same.
 */
final class Json {
  private Json() {}

  /** An object read from JSON, remembering the line its opening brace is on. */
  static final class Obj extends LinkedHashMap<String, Object> {
    final int line;

    Obj(int line) {
      this.line = line;
    }
  }

  /** The text is not JSON; {@code line} says where it stopped making sense. */
  static final class Unreadable extends Exception {
    final int line;

    Unreadable(int line, String message) {
      super(message);
      this.line = line;
    }
  }

  static Object read(String text) throws Unreadable {
    Reader r = new Reader(text);
    r.space();
    Object value = r.value();
    r.space();
    if (r.at < text.length()) throw r.fail("there is more after the end of the JSON");
    return value;
  }

  private static final class Reader {
    final String s;
    int at;
    int line = 1;

    Reader(String s) {
      this.s = s;
    }

    Unreadable fail(String message) {
      return new Unreadable(line, message);
    }

    void space() {
      while (at < s.length()) {
        char c = s.charAt(at);
        if (c == '\n') line++;
        else if (c != ' ' && c != '\t' && c != '\r') return;
        at++;
      }
    }

    Object value() throws Unreadable {
      if (at >= s.length()) throw fail("the JSON ends too soon");
      char c = s.charAt(at);
      return switch (c) {
        case '{' -> object();
        case '[' -> array();
        case '"' -> string();
        case 't' -> word("true", Boolean.TRUE);
        case 'f' -> word("false", Boolean.FALSE);
        case 'n' -> word("null", null);
        default -> {
          if (c == '-' || (c >= '0' && c <= '9')) yield number();
          throw fail("\"" + c + "\" cannot start a JSON value");
        }
      };
    }

    Object word(String word, Object value) throws Unreadable {
      if (!s.startsWith(word, at)) throw fail("expected \"" + word + "\"");
      at += word.length();
      return value;
    }

    Object number() throws Unreadable {
      int start = at;
      if (s.charAt(at) == '-') at++;
      while (at < s.length() && "0123456789.eE+-".indexOf(s.charAt(at)) >= 0) at++;
      String n = s.substring(start, at);
      try {
        if (n.matches("-?(0|[1-9][0-9]*)")) return Long.parseLong(n);
        return Double.parseDouble(n);
      } catch (NumberFormatException e) {
        throw fail("\"" + n + "\" is not a number");
      }
    }

    Obj object() throws Unreadable {
      Obj obj = new Obj(line);
      at++;
      space();
      if (peek() == '}') {
        at++;
        return obj;
      }
      while (true) {
        space();
        if (peek() != '"') throw fail("expected a name in quotes");
        String key = string();
        space();
        if (peek() != ':') throw fail("expected \":\" after \"" + key + "\"");
        at++;
        space();
        if (obj.containsKey(key)) throw fail("\"" + key + "\" is given twice");
        obj.put(key, value());
        space();
        char c = peek();
        at++;
        if (c == '}') return obj;
        if (c != ',') throw fail("expected \",\" or \"}\"");
      }
    }

    List<Object> array() throws Unreadable {
      List<Object> list = new ArrayList<>();
      at++;
      space();
      if (peek() == ']') {
        at++;
        return list;
      }
      while (true) {
        space();
        list.add(value());
        space();
        char c = peek();
        at++;
        if (c == ']') return list;
        if (c != ',') throw fail("expected \",\" or \"]\"");
      }
    }

    char peek() throws Unreadable {
      if (at >= s.length()) throw fail("the JSON ends too soon");
      return s.charAt(at);
    }

    String string() throws Unreadable {
      StringBuilder b = new StringBuilder();
      at++;
      while (true) {
        char c = peek();
        at++;
        if (c == '"') return b.toString();
        if (c == '\n') throw fail("a line break inside a string");
        if (c != '\\') {
          b.append(c);
          continue;
        }
        char e = peek();
        at++;
        switch (e) {
          case '"' -> b.append('"');
          case '\\' -> b.append('\\');
          case '/' -> b.append('/');
          case 'b' -> b.append('\b');
          case 'f' -> b.append('\f');
          case 'n' -> b.append('\n');
          case 'r' -> b.append('\r');
          case 't' -> b.append('\t');
          case 'u' -> {
            if (at + 4 > s.length()) throw fail("a \\u escape needs four hex digits");
            try {
              b.append((char) Integer.parseInt(s.substring(at, at + 4), 16));
            } catch (NumberFormatException x) {
              throw fail("a \\u escape needs four hex digits");
            }
            at += 4;
          }
          default -> throw fail("\"\\" + e + "\" is not an escape JSON knows");
        }
      }
    }
  }

  /** The value as {@code JSON.stringify(value, null, 2)} writes it, with a line break at the end. */
  static String write(Object value) {
    StringBuilder b = new StringBuilder();
    write(b, value, "");
    return b.append('\n').toString();
  }

  private static void write(StringBuilder b, Object v, String indent) {
    switch (v) {
      case null -> b.append("null");
      case String s -> quote(b, s);
      case Boolean x -> b.append(x);
      case Integer n -> b.append(n);
      case Long n -> b.append(n);
      case Double d -> b.append(number(d));
      case Map<?, ?> m -> {
        if (m.isEmpty()) {
          b.append("{}");
          return;
        }
        String inner = indent + "  ";
        b.append("{\n");
        int i = 0;
        for (Map.Entry<?, ?> e : m.entrySet()) {
          b.append(inner);
          quote(b, (String) e.getKey());
          b.append(": ");
          write(b, e.getValue(), inner);
          b.append(++i < m.size() ? ",\n" : "\n");
        }
        b.append(indent).append('}');
      }
      case List<?> list -> {
        if (list.isEmpty()) {
          b.append("[]");
          return;
        }
        String inner = indent + "  ";
        b.append("[\n");
        for (int i = 0; i < list.size(); i++) {
          b.append(inner);
          write(b, list.get(i), inner);
          b.append(i + 1 < list.size() ? ",\n" : "\n");
        }
        b.append(indent).append(']');
      }
      default -> throw new IllegalArgumentException("cannot write " + v.getClass() + " as JSON");
    }
  }

  /** A number as JavaScript writes it: {@code 12}, {@code 12.5}, {@code 0.000001}, {@code 1e-7}, {@code 1e+21}. */
  static String number(double d) {
    if (Double.isNaN(d) || Double.isInfinite(d)) return "null";
    if (d == 0) return "0";
    if (d == Math.rint(d) && Math.abs(d) < 1e21) return Long.toString((long) d);
    // Java writes the shortest digits that read back as the same number, as JavaScript
    // does; only where the point goes differs.
    java.math.BigDecimal exact = new java.math.BigDecimal(Double.toString(d)).stripTrailingZeros();
    double size = Math.abs(d);
    if (size >= 1e-6 && size < 1e21) return exact.toPlainString();
    String digits = exact.unscaledValue().abs().toString();
    int exponent = digits.length() - 1 - exact.scale();
    String mantissa = digits.length() == 1 ? digits : digits.charAt(0) + "." + digits.substring(1);
    return (d < 0 ? "-" : "") + mantissa + "e" + (exponent >= 0 ? "+" : "") + exponent;
  }

  private static void quote(StringBuilder b, String s) {
    b.append('"');
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      switch (c) {
        case '"' -> b.append("\\\"");
        case '\\' -> b.append("\\\\");
        case '\b' -> b.append("\\b");
        case '\f' -> b.append("\\f");
        case '\n' -> b.append("\\n");
        case '\r' -> b.append("\\r");
        case '\t' -> b.append("\\t");
        default -> {
          boolean loneSurrogate =
              Character.isHighSurrogate(c)
                  ? i + 1 >= s.length() || !Character.isLowSurrogate(s.charAt(i + 1))
                  : Character.isLowSurrogate(c)
                      && (i == 0 || !Character.isHighSurrogate(s.charAt(i - 1)));
          if (c < 0x20 || loneSurrogate) b.append(String.format("\\u%04x", (int) c));
          else b.append(c);
        }
      }
    }
    b.append('"');
  }
}

package io.github.muratkeremozcan.playwrightutils.schema;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** A documented path such as {@code /files/{name}.json}. */
final class PathTemplate {

  private static final Comparator<PathTemplate> BY_PRECISION =
      Comparator.comparingInt(PathTemplate::literalSegments)
          .thenComparingInt(PathTemplate::literalCharacters);

  private final String text;
  private final List<Segment> segments;

  PathTemplate(String text) {
    this.text = text;
    this.segments = segments(text).stream().map(Segment::parse).toList();
  }

  /**
   * Finds the documented path of a request: the same path, else the matching template with the most
   * literal segments, then the most literal characters beside its parameters.
   */
  static String find(Collection<String> documentedPaths, String requestedPath) {
    var path = requestedPath.split("[?#]", 2)[0];
    if (documentedPaths.contains(path)) {
      return path;
    }
    var matches =
        documentedPaths.stream()
            .map(PathTemplate::new)
            .filter(template -> template.matches(path))
            .toList();
    var best =
        matches.stream()
            .max(BY_PRECISION)
            .orElseThrow(() ->
                new OpenApiGapException(
                    "Path \"" + path + "\" is not documented in the OpenAPI document"));
    var rivals = matches.stream().filter(match -> BY_PRECISION.compare(match, best) == 0).toList();
    if (!rivals.equals(List.of(best))) {
      throw new OpenApiGapException(
          rivals.stream()
              .map(rival -> rival.text)
              .collect(
                  Collectors.joining(
                      ", ", "Path \"" + path + "\" is ambiguous in the OpenAPI document: ", "")));
    }
    return best.text;
  }

  boolean matches(String path) {
    var values = segments(path);
    if (values.size() != segments.size()) {
      return false;
    }
    for (var index = 0; index < values.size(); index++) {
      if (!segments.get(index).matches(values.get(index))) {
        return false;
      }
    }
    return true;
  }

  private int literalSegments() {
    return (int) segments.stream().filter(Segment::isLiteral).count();
  }

  /** Whole segments are left out, because the length of a name says nothing about precision. */
  private int literalCharacters() {
    return segments.stream()
        .filter(segment -> !segment.isLiteral())
        .flatMap(segment -> segment.literals().stream())
        .mapToInt(String::length)
        .sum();
  }

  private static List<String> segments(String path) {
    return Arrays.asList(path.split("/", -1));
  }

  /**
   * One part between two slashes.
   *
   * @param literals the texts around the parameters, so {@code {name}.json} gives an empty text and
   *     {@code .json}
   */
  private record Segment(List<String> literals) {

    /** Searches for braces by hand, because a pattern is slow on many opening braces. */
    static Segment parse(String text) {
      var literals = new ArrayList<String>();
      var literalStart = 0;
      var open = text.indexOf('{');
      while (open >= 0) {
        var close = text.indexOf('}', open + 1);
        if (close < 0) {
          break;
        }
        var next = open + 1;
        // Empty braces name no parameter, so they are plain text.
        if (close > next) {
          literals.add(text.substring(literalStart, open));
          literalStart = close + 1;
          next = literalStart;
        }
        open = text.indexOf('{', next);
      }
      literals.add(text.substring(literalStart));
      return new Segment(literals);
    }

    boolean isLiteral() {
      return literals.size() == 1;
    }

    /** Each parameter takes one or more characters. */
    boolean matches(String value) {
      var first = literals.getFirst();
      if (isLiteral()) {
        return first.equals(value);
      }
      if (!value.startsWith(first)) {
        return false;
      }
      var position = first.length();
      for (var literal : literals.subList(1, literals.size() - 1)) {
        // The earliest match leaves the most text for the rest, so no other one has to be tried.
        var found = value.indexOf(literal, position + 1);
        if (found <= position) {
          return false;
        }
        position = found + literal.length();
      }
      var last = literals.getLast();
      return value.length() - last.length() > position && value.endsWith(last);
    }
  }
}

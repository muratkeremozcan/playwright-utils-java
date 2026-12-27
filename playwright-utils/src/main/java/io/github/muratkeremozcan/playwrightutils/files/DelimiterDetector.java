package io.github.muratkeremozcan.playwrightutils.files;

import java.util.ArrayList;
import java.util.List;

/** Guesses the delimiter of CSV text from its first records. */
final class DelimiterDetector {

  private static final int SAMPLE_SIZE = 5;
  private static final char QUOTE = '"';

  /** In order of preference, which settles ties. */
  private static final List<Character> CANDIDATES = List.of(',', ';', '\t', '|');

  private DelimiterDetector() {}

  static String detect(String content) {
    var sample = firstRecords(content);
    var best = CANDIDATES.getFirst();
    var bestScore = 0.0;
    for (var candidate : CANDIDATES) {
      var score = score(sample, candidate);
      if (score > bestScore) {
        best = candidate;
        bestScore = score;
      }
    }
    return best.toString();
  }

  /** Scores high when every record holds the same, large number of fields. */
  private static double score(List<String> sample, char delimiter) {
    var counts =
        sample.stream()
            .mapToLong(text -> text.chars().filter(character -> character == delimiter).count())
            .toArray();
    var total = 0L;
    for (var count : counts) {
      total += count;
    }
    if (total == 0) {
      return 0;
    }
    var average = (double) total / counts.length;
    var variance = 0.0;
    for (var count : counts) {
      variance += Math.pow(count - average, 2) / counts.length;
    }
    return total * (average + 1) / (1 + variance);
  }

  /** Returns the first records without their quoted parts, which may hold any character. */
  private static List<String> firstRecords(String content) {
    var records = new ArrayList<String>();
    var current = new StringBuilder();
    var quoted = false;
    for (var index = 0; index < content.length() && records.size() < SAMPLE_SIZE; index++) {
      var character = content.charAt(index);
      if (character == QUOTE) {
        quoted = !quoted;
      } else if (!quoted && (character == '\n' || character == '\r')) {
        addUnlessBlank(records, current);
      } else if (!quoted) {
        current.append(character);
      }
    }
    if (records.size() < SAMPLE_SIZE) {
      addUnlessBlank(records, current);
    }
    return records;
  }

  private static void addUnlessBlank(List<String> records, StringBuilder current) {
    // A line of tabs is blank to String.isBlank, but it may hold empty fields.
    if (!current.isEmpty()) {
      records.add(current.toString());
      current.setLength(0);
    }
  }
}

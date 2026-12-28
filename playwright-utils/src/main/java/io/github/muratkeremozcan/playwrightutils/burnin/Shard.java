package io.github.muratkeremozcan.playwrightutils.burnin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * One part of a burn-in that several jobs share.
 *
 * @param index the number of this part, from 1
 * @param total how many parts there are
 */
record Shard(int index, int total) {

  private static final Pattern FORMAT = Pattern.compile("(\\d+)/(\\d+)");

  Shard {
    if (index < 1 || index > total) {
      throw invalid(index + "/" + total, null);
    }
  }

  static Shard parse(String value) {
    var match = FORMAT.matcher(value.strip());
    if (!match.matches()) {
      throw invalid(value, null);
    }
    try {
      return new Shard(Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2)));
    } catch (NumberFormatException e) {
      throw invalid(value, e);
    }
  }

  /**
   * Returns the test classes of this part, in their given order. The heaviest class goes first, and
   * each one joins the lightest part so far. Every job computes the same parts, because ties are
   * settled by name and by the lowest part.
   *
   * @param testCounts the test classes and how many tests each one holds, at least one
   */
  List<AffectedTest> select(List<AffectedTest> tests, Map<AffectedTest, Integer> testCounts) {
    var heaviestFirst = new ArrayList<>(tests);
    heaviestFirst.sort(
        Comparator.<AffectedTest>comparingInt(testCounts::get)
            .reversed()
            .thenComparing(AffectedTest::module)
            .thenComparing(AffectedTest::className));

    // Parts beyond the number of classes stay empty, so they need no load.
    var loads = new long[Math.min(total, tests.size())];
    var selected = new HashSet<AffectedTest>();
    for (var test : heaviestFirst) {
      var lightest = 0;
      for (var part = 1; part < loads.length; part++) {
        if (loads[part] < loads[lightest]) {
          lightest = part;
        }
      }
      loads[lightest] += testCounts.get(test);
      if (lightest == index - 1) {
        selected.add(test);
      }
    }
    return tests.stream().filter(selected::contains).toList();
  }

  @Override
  public String toString() {
    return index + "/" + total;
  }

  private static BurnInException invalid(String value, Throwable cause) {
    return new BurnInException(
        ("Invalid shard '%s'. Expected the format i/n with whole numbers where 1 <= i <= n,"
                + " for example 2/3")
            .formatted(value),
        cause);
  }
}

package io.github.muratkeremozcan.playwrightutils.burnin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ShardTest {

  private static final int HEAVIEST = 9;

  // 125 classes that hold 1 to 9 tests each.
  private static final List<AffectedTest> TESTS =
      IntStream.range(0, 125).mapToObj(number -> test("app.T" + number)).toList();
  private static final Map<AffectedTest, Integer> COUNTS = counts();

  @ParameterizedTest
  @ValueSource(ints = {1, 2, 3, 5, 8, 200})
  void coversEveryClassExactlyOnce(int total) {
    var all = parts(total).stream().flatMap(List::stream).toList();

    assertThat(all).containsExactlyInAnyOrderElementsOf(TESTS);
  }

  @ParameterizedTest
  @ValueSource(ints = {2, 3, 5, 8})
  void balancesTheTestCountToWithinTheHeaviestClass(int total) {
    var loads =
        parts(total).stream()
            .mapToInt(part -> part.stream().mapToInt(COUNTS::get).sum())
            .summaryStatistics();

    assertThat(loads.getMax() - loads.getMin()).isLessThanOrEqualTo(HEAVIEST);
  }

  @Test
  void givesTheSamePartsForAnyOrderOfTheInput() {
    var shard = new Shard(2, 3);

    assertThat(shard.select(TESTS.reversed(), COUNTS))
        .containsExactlyElementsOf(shard.select(TESTS, COUNTS).reversed());
  }

  @Test
  void keepsTheInputOrderAndSettlesTiesByNameThenLowestPart() {
    var tests = List.of(test("app.C"), test("app.A"), test("app.B"));
    var equal = Map.of(tests.get(0), 1, tests.get(1), 1, tests.get(2), 1);

    assertThat(new Shard(1, 2).select(tests, equal)).containsExactly(test("app.C"), test("app.A"));
    assertThat(new Shard(2, 2).select(tests, equal)).containsExactly(test("app.B"));
  }

  @Test
  void readsValuesWithSurroundingBlanks() {
    assertThat(Shard.parse("2/3")).isEqualTo(new Shard(2, 3));
    assertThat(Shard.parse(" 1/1 ")).isEqualTo(new Shard(1, 1));
  }

  @ParameterizedTest
  @ValueSource(strings = {"3/2", "0/2", "0/0", "a/b", "", "2", "1/", "-1/2", "1/99999999999"})
  void rejectsAnInvalidValue(String value) {
    assertThatExceptionOfType(BurnInException.class)
        .isThrownBy(() -> Shard.parse(value))
        .withMessageStartingWith("Invalid shard '%s'. Expected the format i/n", value);
  }

  private static List<List<AffectedTest>> parts(int total) {
    return IntStream.rangeClosed(1, total)
        .mapToObj(index -> new Shard(index, total).select(TESTS, COUNTS))
        .toList();
  }

  private static Map<AffectedTest, Integer> counts() {
    var counts = new HashMap<AffectedTest, Integer>();
    for (var number = 0; number < TESTS.size(); number++) {
      counts.put(TESTS.get(number), number * 7 % HEAVIEST + 1);
    }
    return counts;
  }

  private static AffectedTest test(String className) {
    return new AffectedTest(":api", className);
  }
}

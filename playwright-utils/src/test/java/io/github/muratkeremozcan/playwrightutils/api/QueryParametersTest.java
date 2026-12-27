package io.github.muratkeremozcan.playwrightutils.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class QueryParametersTest {

  enum Sort {
    NEWEST
  }

  record Range(LocalDate from, Instant until) {}

  record Search(
      @JsonProperty("page_size") int pageSize,
      boolean active,
      Sort sort,
      Optional<String> author,
      Range range,
      BigDecimal amount) {}

  record Text(String zulu, String alpha) {}

  @Test
  void flattensObjectsAndListsToAnyDepth() {
    var query =
        Map.of("a", Map.of("b", List.of(Map.of("c", Map.of("d", 1)), List.of("x", List.of("y")))));

    assertThat(QueryParameters.of(query))
        .containsOnly(
            entry("a[b][0][c][d]", "1"), entry("a[b][1][0]", "x"), entry("a[b][1][1][0]", "y"));
  }

  @Test
  void writesEachScalarAsText() {
    var query =
        new Search(
            5,
            false,
            Sort.NEWEST,
            Optional.of("Ada"),
            new Range(LocalDate.of(2010, 7, 16), Instant.parse("2010-07-16T10:00:00Z")),
            new BigDecimal("12.50"));

    assertThat(QueryParameters.of(query))
        .containsOnly(
            entry("page_size", "5"),
            entry("active", "false"),
            entry("sort", "NEWEST"),
            entry("author", "Ada"),
            entry("range[from]", "2010-07-16"),
            entry("range[until]", "2010-07-16T10:00:00Z"),
            entry("amount", "12.50"));
  }

  @Test
  void omitsNullsAndEmptyContainersAndKeepsEmptyText() {
    var query = new LinkedHashMap<String, Object>();
    query.put("none", null);
    query.put("absent", Optional.empty());
    query.put("list", List.of());
    query.put("map", Map.of());
    query.put("blank", "");
    query.put("nested", new Text(null, "set"));

    assertThat(QueryParameters.of(query))
        .containsExactly(entry("blank", ""), entry("nested[alpha]", "set"));
  }

  @Test
  void keepsTheIndexOfItemsAfterNull() {
    var query = Map.of("ids", Arrays.asList(10, null, 30));

    assertThat(QueryParameters.of(query))
        .containsOnly(entry("ids[0]", "10"), entry("ids[2]", "30"));
  }

  @Test
  void keepsTheDeclaredOrderOfFields() {
    assertThat(QueryParameters.of(new Text("1", "2")))
        .containsExactly(entry("zulu", "1"), entry("alpha", "2"));
  }

  @Test
  void treatsNullAsNoQuery() {
    assertThat(QueryParameters.of(null)).isEmpty();
  }

  @Test
  void rejectsValuesWithoutNamedFields() {
    for (var query : List.of("page=1", 7, List.of("a"))) {
      assertThatThrownBy(() -> QueryParameters.of(query))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining(query.getClass().getName());
    }
  }
}

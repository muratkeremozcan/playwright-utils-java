package io.github.muratkeremozcan.playwrightutils.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PathTemplateTest {

  private static final List<String> DOCUMENTED =
      List.of(
          "/movies/{id}",
          "/movies/latest",
          "/movies/{id}/cast/{actor}",
          "/files/{name}.json",
          "/files/{name}",
          "/tiles/{z}-{x}");

  @ParameterizedTest
  @CsvSource({
    "/movies/latest, /movies/latest",
    "/movies/latest?x=/y, /movies/latest",
    "/movies/42, /movies/{id}",
    "/movies/{movieId}, /movies/{id}",
    "/movies/42/cast/7, /movies/{id}/cast/{actor}",
    "/files/a.json, /files/{name}.json",
    "/files/a, /files/{name}",
    "/files/.json, /files/{name}",
    "/tiles/3-4, /tiles/{z}-{x}",
    "/tiles/3--4, /tiles/{z}-{x}",
  })
  void findsTheMostPreciseTemplate(String path, String documented) {
    assertThat(PathTemplate.find(DOCUMENTED, path)).isEqualTo(documented);
  }

  @ParameterizedTest
  @CsvSource({
    "/movies",
    "/movies/",
    "/movies/1/",
    "/Movies/1",
    "/tiles/-4",
    "/tiles/3-",
    "/tiles/34"
  })
  void rejectsPathsThatFitNoTemplate(String path) {
    assertThatThrownBy(() -> PathTemplate.find(DOCUMENTED, path))
        .hasMessage("Path \"%s\" is not documented in the OpenAPI document", path);
  }

  @ParameterizedTest
  @CsvSource({"/a/{x}/c, /a/b/{y}, /a/b/c", "/aa/{x}, /{y}/bbb, /aa/bbb"})
  void rejectsAmbiguousTemplates(String first, String second, String path) {
    assertThatThrownBy(() -> PathTemplate.find(List.of(first, second), path))
        .hasMessage(
            "Path \"%s\" is ambiguous in the OpenAPI document: %s, %s", path, first, second);
  }

  @ParameterizedTest
  @CsvSource({
    "/a/{}/b, /a/{}/b, true",
    "/a/{}/b, /a/x/b, false",
    "/{{a}, /x, true",
    "/{a{b}c}, /xc}, true",
    "/}{, /}{, true",
    "/{unclosed, /x, false",
    "/{}}{x}, /{}}1, true",
    "/{a}{b}, /1, false",
    "/{a}{b}, /12, true",
  })
  void readsUnusualBraces(String template, String path, boolean matches) {
    assertThat(new PathTemplate(template).matches(path)).isEqualTo(matches);
  }

  @Test
  void staysFastOnHostileInput() {
    var parameters =
        IntStream.range(0, 8)
            .mapToObj(index -> "{p" + index + "}")
            .collect(Collectors.joining("-"));
    var template = "/r/" + parameters + ".json";
    var path = "/r/" + "a-".repeat(200) + "a.txt";
    var braces = "{".repeat(200_000);

    Assertions.assertTimeoutPreemptively(
        Duration.ofSeconds(2),
        () -> {
          assertThat(new PathTemplate(template).matches(path)).isFalse();
          assertThat(new PathTemplate(braces).matches(braces)).isTrue();
        });
  }
}

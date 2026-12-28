package io.github.muratkeremozcan.playwrightutils.burnin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BurnInConfigTest {

  @TempDir Path folder;

  @Test
  void fillsInDefaults() throws IOException {
    var config = read("{ \"modules\": [{ \"name\": \":api\", \"folder\": \"api\" }] }");

    assertThat(config.repeat()).isEqualTo(3);
    assertThat(config.percentage()).isEqualTo(100);
    assertThat(config.skipPatterns()).isEqualTo(BurnInOptions.DEFAULT_SKIP_PATTERNS);
    assertThat(config.testPatterns()).isEqualTo(BurnInOptions.DEFAULT_TEST_PATTERNS);
    assertThat(config.modulesWithServer()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "null",
        "[]",
        "{ \"repeats\": 5 }",
        "{ \"repeat\": 0 }",
        "{ \"repeat\": \"5\" }",
        "{ \"repeat\": 2.5 }",
        "{ \"repeat\": 5 } x",
        "{ \"modules\": [{ \"name\": \":api\" }] }",
        "{ \"modules\": [{ \"name\": \"api\", \"folder\": \"api\" }] }",
        "{ \"modules\": [null] }"
      })
  void rejectsAnInvalidFile(String json) {
    assertThatExceptionOfType(BurnInException.class).isThrownBy(() -> read(json));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{}",
        "{ \"modules\": [{ \"name\": \":a\", \"folder\": \"a\" }], \"percentage\": 0 }",
        "{ \"modules\": [{ \"name\": \":a\", \"folder\": \"a\" }], \"skipPatterns\": [\"{a,b}\"] }"
      })
  void rejectsValuesThatTheAnalyzerRejects(String json) throws IOException {
    var config = read(json);

    assertThatExceptionOfType(BurnInException.class)
        .isThrownBy(() -> config.options(folder, "main"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"--repeat=0", "--repeat=x", "--repeat=2.5", "--repeat", "--other", "x"})
  void rejectsAnInvalidCommandLine(String argument) {
    assertThatExceptionOfType(BurnInException.class)
        .isThrownBy(() -> BurnInArguments.parse(argument));
  }

  private BurnInConfig read(String json) throws IOException {
    return BurnInConfig.read(Files.writeString(folder.resolve("burn-in.json"), json));
  }
}

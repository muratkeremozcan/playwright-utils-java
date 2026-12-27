package io.github.muratkeremozcan.playwrightutils.log;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

final class LogTest {

  private static final LogOptions PLAIN =
      LogOptions.builder().colorize(false).timestamps(false).workerId(false).build();

  private final Map<String, String> environment = new HashMap<>();
  private final Log log = new Log(environment::get);
  private ConsoleCapture console;

  @TempDir private Path logs;

  @BeforeEach
  void captureConsole() {
    console = new ConsoleCapture();
    log.configure(PLAIN);
    log.configure(LogOptions.builder().outputDir(logs).build());
  }

  @AfterEach
  void restore() {
    console.close();
    Loggers.reset();
  }

  @Test
  void printsEachLevelInItsOwnForm() {
    logEveryLevel();

    assertThat(console.text().lines())
        .containsExactly("one", "==== two ====", "✓ three", "⚠ four", "✖ five", "🔍 six");
  }

  @Test
  void colorsEachLevelDifferently() {
    log.configure(LogOptions.builder().colorize(true).build());

    logEveryLevel();

    assertThat(console.text().lines())
        .containsExactly(
            "\u001B[1m\u001B[37mone\u001B[0m",
            "\u001B[1m\u001B[36m==== two ====\u001B[0m",
            "\u001B[1m\u001B[32m✓ three\u001B[0m",
            "\u001B[1m\u001B[33m⚠ four\u001B[0m",
            "\u001B[1m\u001B[31m✖ five\u001B[0m",
            "\u001B[1m\u001B[90m🔍 six\u001B[0m");
  }

  @Test
  void startsWithTimeAndWorkerByDefault() {
    log.configure(LogOptions.defaults());

    log.success("ready");

    assertThat(console.text())
        .matches("\\[\\d\\d:\\d\\d:\\d\\d] \\[W\\d+] \u001B\\[1m\u001B\\[32m✓ ready\u001B\\[0m\\R");
  }

  @Test
  void dropsEntriesBelowTheMinimumLevelFromEveryOutput() throws IOException {
    log.configure(LogOptions.builder().level(LogLevel.WARNING).file(true).build());

    log.info("hidden");
    assertThat(console.text()).isEmpty();
    assertThat(files()).isEmpty();

    logEveryLevel();
    assertThat(console.text().lines()).containsExactly("⚠ four", "✖ five");
    assertThat(entries(onlyFile())).containsExactly("⚠ four", "✖ five");
  }

  @Test
  void ordersLevelsFromDebugToError() {
    assertThat(LogLevel.values())
        .containsExactly(
            LogLevel.DEBUG,
            LogLevel.INFO,
            LogLevel.STEP,
            LogLevel.SUCCESS,
            LogLevel.WARNING,
            LogLevel.ERROR);
  }

  @Test
  void printsObjectsAsFormattedJson() {
    log.info(new Movie("Inception", 2010));

    assertThat(console.text().lines())
        .containsExactly("", "{", "  \"name\" : \"Inception\",", "  \"year\" : 2010", "}");
  }

  @Test
  void printsPlainValuesAndEmptyMessages() {
    log.info(42);
    log.info(null);
    log.info("");
    log.info(new StringBuilder("built"));

    assertThat(console.text().lines()).containsExactly("42", "null", "(empty message)", "built");
  }

  @Test
  void fallsBackToTextForObjectsWithoutJsonForm() {
    log.info(new Loop());

    assertThat(console.text().lines()).containsExactly("a loop");
  }

  @Test
  void fallsBackToTextForObjectsWithoutGetters() {
    log.info(new Opaque());
    log.info(List.of(new Opaque()));
    log.info(Map.of("response", new Opaque()));
    log.info(new Holder("kept", new Opaque()));

    assertThat(console.text().lines())
        .containsExactly(
            "opaque 200",
            "[opaque 200]",
            "{response=opaque 200}",
            "Holder[name=kept, content=opaque 200]");
  }

  @Test
  void writesNoFileUnlessEnabled() throws IOException {
    log.info("console only");

    assertThat(files()).isEmpty();
  }

  @Test
  void writesToTheSharedFileOutsideTests() throws IOException {
    log.configure(LogOptions.builder().file(true).build());

    log.info("first");
    log.info("second");

    assertThat(onlyFile()).hasFileName("test-logs.log");
    assertThat(entries(onlyFile())).containsExactly("first", "second");
  }

  @Test
  void stripsColorsFromFiles() throws IOException {
    log.configure(LogOptions.builder().file(true).colorize(true).build());

    log.error("plain \u001B[38;5;208morange\u001B[0m \u001B[1;31mred\u001B[m");

    assertThat(console.text()).contains("\u001B[31m");
    assertThat(Files.readString(onlyFile())).doesNotContain("\u001B");
    assertThat(entries(onlyFile())).containsExactly("✖ plain orange red");
  }

  @Test
  void reportsFilesItCannotWriteAndContinues() throws IOException {
    var blocked = Files.createFile(logs.resolve("not-a-folder"));
    log.configure(LogOptions.builder().file(true).outputDir(blocked).build());

    assertThatCode(() -> log.info("still printed")).doesNotThrowAnyException();

    assertThat(console.text()).contains("still printed");
  }

  @Test
  void appliesCallOptionsToThatCallOnly() throws IOException {
    log.info("quiet", LogOptions.builder().console(false).build());
    log.info("loud");
    log.info("filed", LogOptions.builder().console(false).file(true).build());
    log.info("dropped", LogOptions.builder().level(LogLevel.ERROR).build());
    log.debug("last");

    assertThat(console.text().lines()).containsExactly("loud", "🔍 last");
    assertThat(entries(onlyFile())).containsExactly("filed");
  }

  @Test
  void keepsEarlierConfigurationThatIsNotSetAgain() {
    log.configure(LogOptions.builder().level(LogLevel.ERROR).build());
    log.configure(LogOptions.builder().console(true).build());

    log.info("hidden");

    assertThat(console.text()).isEmpty();
  }

  @ParameterizedTest
  @CsvSource({"SILENT, false, 0", "DISABLE_CONSOLE_LOGS, false, 1", "DISABLE_FILE_LOGS, true, 0"})
  void switchesOutputsOffByVariable(String variable, boolean printed, int fileCount)
      throws IOException {
    environment.put(variable, "true");
    var both = LogOptions.builder().console(true).file(true).build();
    log.configure(both);

    log.info("message", both);

    assertThat(console.text().contains("message")).isEqualTo(printed);
    assertThat(files()).hasSize(fileCount);
  }

  @ParameterizedTest
  @ValueSource(strings = {"false", "", "1", "TRUE"})
  void ignoresOtherVariableValues(String value) {
    environment.put("SILENT", value);

    log.info("message");

    assertThat(console.text()).contains("message");
  }

  @Test
  void givesEachThreadItsOwnWorkerPrefix() throws Exception {
    log.configure(LogOptions.builder().workerId(true).build());
    Callable<Object> logTwice =
        () -> {
          log.info("a");
          log.info("b");
          return null;
        };

    try (var first = Executors.newSingleThreadExecutor();
        var second = Executors.newSingleThreadExecutor()) {
      first.submit(logTwice).get();
      second.submit(logTwice).get();
    }

    var prefixes = console.text().lines().map(line -> line.split(" ")[0]).toList();
    assertThat(prefixes).hasSize(4).allMatch(prefix -> prefix.matches("\\[W\\d+]"));
    assertThat(prefixes.get(0)).isEqualTo(prefixes.get(1)).isNotEqualTo(prefixes.get(2));
    assertThat(prefixes.get(2)).isEqualTo(prefixes.get(3));
  }

  @Test
  void returnsTheResultOfStep() {
    int answer = log.step("Compute the answer", () -> 42);

    assertThat(answer).isEqualTo(42);
    assertThat(console.text().lines()).hasSize(2).first().isEqualTo("==== Compute the answer ====");
    assertThat(console.text())
        .containsPattern("==== Compute the answer \\(done in \\d+ ms\\) ====");
  }

  @Test
  void acceptsMethodReferencesAndBodiesWithoutResult() {
    List<String> calls = new ArrayList<>();

    String text = log.step("Reference", this::hello);
    log.step(
        "Block",
        () -> {
          calls.add(text);
        });

    assertThat(calls).containsExactly("hello");
  }

  @Test
  void logsNestedStepsInOrder() {
    log.step("Outer", () -> log.step("Inner", () -> log.info("work")));

    assertThat(console.text().lines().map(line -> line.replaceAll("\\d+ ms", "N ms")))
        .containsExactly(
            "==== Outer ====",
            "==== Inner ====",
            "work",
            "==== Inner (done in N ms) ====",
            "==== Outer (done in N ms) ====");
  }

  @Test
  void logsTheFailedStepAndRethrowsTheSameCheckedException() {
    var failure = new IOException("disk is full");

    var thrown = catchThrowable(() -> log.step("Save the movie", () -> fail(failure)));

    assertThat(thrown).isSameAs(failure);
    assertThat(console.text().lines())
        .last()
        .asString()
        .matches(
            "✖ Step failed: Save the movie \\(after \\d+ ms\\): "
                + "java\\.io\\.IOException: disk is full");
  }

  @Test
  void logsStepsThatFailAnAssertion() {
    assertThatThrownBy(() -> log.step("Check", () -> assertThat(1).isEqualTo(2)))
        .isInstanceOf(AssertionError.class);
    assertThat(console.text()).contains("✖ Step failed: Check");
  }

  private void logEveryLevel() {
    log.info("one");
    log.step("two");
    log.success("three");
    log.warning("four");
    log.error("five");
    log.debug("six");
  }

  private String hello() {
    return "hello";
  }

  private static int fail(IOException failure) throws IOException {
    throw failure;
  }

  private List<Path> files() throws IOException {
    return LogFileReader.files(logs);
  }

  private Path onlyFile() throws IOException {
    assertThat(files()).hasSize(1);
    return files().getFirst();
  }

  private static List<String> entries(Path file) throws IOException {
    return LogFileReader.entries(file);
  }

  record Movie(String name, int year) {}

  record Holder(String name, Opaque content) {}

  static class Opaque {

    @Override
    public String toString() {
      return "opaque 200";
    }
  }

  static class Loop {

    public Loop getSelf() {
      return this;
    }

    @Override
    public String toString() {
      return "a loop";
    }
  }
}

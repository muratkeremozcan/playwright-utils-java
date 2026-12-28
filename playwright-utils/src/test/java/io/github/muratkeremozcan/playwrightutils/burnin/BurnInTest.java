package io.github.muratkeremozcan.playwrightutils.burnin;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import io.github.muratkeremozcan.playwrightutils.internal.Logger;
import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BurnInTest {

  private static final String A = "app.ATest";
  private static final String B = "app.BTest";
  private static final String C = "app.CTest";
  private static final String E2E = "app.E2eTest";
  private static final String CONFIG = "config/burn-in.json";
  private static final String BASE_URL = "BASE_URL";

  @TempDir Path folder;

  private HttpServer server;
  private final List<String> messages = new ArrayList<>();
  private final Map<String, String> environment = new HashMap<>(System.getenv());

  @BeforeEach
  void recordMessages() {
    environment.remove(BASE_URL);
    Loggers.register(
        (Logger)
            Proxy.newProxyInstance(
                Logger.class.getClassLoader(),
                new Class<?>[] {Logger.class},
                (proxy, method, arguments) -> {
                  messages.add(method.getName() + ": " + arguments[0]);
                  return null;
                }));
  }

  @AfterEach
  void restoreLogger() {
    Loggers.reset();
    if (server != null) {
      server.stop(0);
    }
  }

  // --- Repetitions ---

  @Test
  void runsEachSelectedTestThreeTimesByDefault() {
    var project = projectWithTests("A", "B", "C");
    final var gradle = FakeGradle.install(project);
    change(project, "A", "B");

    assertThat(burnIn(project)).isEqualTo(BurnIn.PASSED);

    assertThat(gradle.repetitions()).containsExactly(List.of(A, B), List.of(A, B), List.of(A, B));
    assertThat(messages)
        .last()
        .isEqualTo("success: Burn-in passed: 2 test classes, 3 repetitions, 6 test executions.");
  }

  @Test
  void startsGradleWithSeparateArgumentsAndWithoutReuse() {
    var project = projectWithTests("A", "B");
    final var gradle = FakeGradle.install(project);
    change(project, "A", "B");

    burnIn(project, "--repeat=1");

    var work = project.root().resolve(BurnInRunner.WORK_FOLDER);
    var options = List.of("--init-script", work.resolve("burn-in.init.gradle").toString());
    assertThat(gradle.calls()).hasSize(2);
    assertThat(gradle.calls().get(0))
        .startsWith(options.toArray(String[]::new))
        .endsWith(
            "-PburnInReports=" + work.resolve("list"),
            "--continue",
            ":api:test",
            "--rerun",
            "--test-dry-run",
            "--tests",
            A,
            "--tests",
            B);
    assertThat(gradle.calls().get(1))
        .endsWith(
            "-PburnInReports=" + work.resolve("repetition-1"),
            "--continue",
            ":api:test",
            "--rerun",
            "--tests",
            A,
            "--tests",
            B);
  }

  @Test
  void failsWhenOneRepetitionFailsAndStillRunsTheOthers() {
    var project = projectWithTests("A", "B");
    final var gradle = FakeGradle.install(project).failsIn(2, B);
    change(project, "A", "B");

    assertThat(burnIn(project)).isEqualTo(BurnIn.FAILED);

    assertThat(gradle.repetitions()).hasSize(3);
    assertThat(messages)
        .last()
        .asString()
        .startsWith(
            "error: Burn-in failed in 1 of 3 repetitions:%n  Repetition 2: ".formatted() + B)
        .doesNotContain(A);
  }

  @Test
  void failsWhenGradleBreaksBetweenTests() {
    var project = projectWithTests("A");
    FakeGradle.install(project).breaks("repetition-3");
    change(project, "A");

    assertThat(burnIn(project)).isEqualTo(BurnIn.FAILED);
    assertThat(messages).last().asString().contains("Repetition 3: Gradle failed without a failed");
  }

  @Test
  void showsWhatGradleSaidWhenItCannotListTheTests() {
    var project = projectWithTests("A");
    final var gradle = FakeGradle.install(project).breaks("list");
    change(project, "A");

    assertThat(burnIn(project)).isEqualTo(BurnIn.FAILED);
    assertThat(messages).last().asString().contains("could not list", "the build is broken");
    assertThat(gradle.calls()).hasSize(1);
  }

  @Test
  void startsNothingForDocumentation() {
    var project = projectWithTests("A");
    final var gradle = FakeGradle.install(project);
    project.commitAndBranch().write("docs/log.md", "text");

    assertThat(burnIn(project)).isEqualTo(BurnIn.PASSED);

    assertThat(gradle.calls()).isEmpty();
    assertThat(messages)
        .last()
        .isEqualTo("success: The change affects no test. There is nothing to burn in.");
  }

  // --- Classes without a test to run ---

  @Test
  void namesClassesWithoutRunnableTestsAndRepeatsTheOthers() {
    var project = projectWithTests("A", "B");
    final var gradle = FakeGradle.install(project).testCount(B, 0);
    change(project, "A", "B");

    assertThat(burnIn(project)).isEqualTo(BurnIn.PASSED);

    assertThat(gradle.repetitions()).containsOnly(List.of(A)).hasSize(3);
    assertThat(warnings()).singleElement().asString().contains("leaves out 1 affected class", B);
  }

  @Test
  void saysThatNothingRanWhenNoClassHoldsRunnableTests() {
    var project = projectWithTests("A");
    final var gradle = FakeGradle.install(project).testCount(A, 0);
    change(project, "A");

    assertThat(burnIn(project)).isEqualTo(BurnIn.PASSED);

    assertThat(gradle.calls()).hasSize(1);
    assertThat(messages)
        .last()
        .isEqualTo("warning: Burn-in ran no test, because no affected class holds one to run.");
  }

  @Test
  void namesClassesWhoseTestsWereAllSkipped() {
    var project = projectWithTests("A", "B");
    FakeGradle.install(project).skips(B);
    change(project, "A", "B");

    assertThat(burnIn(project)).isEqualTo(BurnIn.PASSED);

    assertThat(warnings())
        .singleElement()
        .asString()
        .contains("was skipped in every repetition", B);
    assertThat(messages)
        .last()
        .asString()
        .contains("passed: 1 test class, 3 repetitions, 3 test executions");
  }

  @Test
  void doesNotCallSkippedTestsPassed() {
    var project = projectWithTests("A");
    FakeGradle.install(project).skips(A);
    change(project, "A");

    assertThat(burnIn(project)).isEqualTo(BurnIn.PASSED);

    assertThat(messages).last().isEqualTo("warning: Burn-in ran no test.");
  }

  // --- Config file ---

  @Test
  void readsPatternsRepeatsAndPercentageFromTheConfigFile() {
    var project = projectWithTests("A", "B", "C", "D");
    project
        .javaClass("api/src/test/java", "ACheck", "")
        .write(
            CONFIG,
            """
            {
              "modules": [{ "name": ":api", "folder": "api" }],
              "skipPatterns": ["**/BTest.java"],
              "testPatterns": ["**/*Test.java", "**/*Check.java"],
              "percentage": 50,
              "repeat": 5
            }
            """);
    final var gradle = FakeGradle.install(project);
    project.compile("api").commitAndBranch();
    edit(project, "ATest", "BTest", "CTest", "DTest", "ACheck");

    assertThat(burnIn(project)).isEqualTo(BurnIn.PASSED);

    // Four of the five changed tests are not skipped, and half of them are two.
    assertThat(gradle.repetitions()).containsOnly(List.of("app.ACheck", A)).hasSize(5);
  }

  @Test
  void prefersTheRepeatCountOfTheCommandLine() {
    var project = projectWithTests("A");
    final var gradle = FakeGradle.install(project);
    change(project, "A");

    burnIn(project, "--repeat=2");

    assertThat(gradle.repetitions()).hasSize(2);
  }

  @Test
  void comparesWithTheGivenBase() {
    var project = projectWithTests("A", "B");
    final var gradle = FakeGradle.install(project);
    change(project, "A");
    project.commit().git("tag", "first");
    edit(project, "BTest");

    burnIn(project, "--base=first", "--repeat=1");

    assertThat(gradle.repetitions()).containsExactly(List.of(B));
  }

  @Test
  void namesTheMissingBase() {
    var project = projectWithTests("A");
    change(project, "A");

    assertThat(burnIn(project, "--base=nowhere")).isEqualTo(BurnIn.FAILED);
    assertThat(messages).last().asString().contains("'nowhere' does not exist");
  }

  // --- Shards ---

  @Test
  void splitsTheTestsIntoBalancedShardsThatCoverEverything() {
    var project = projectWithTests("A", "B", "C", "D", "E", "F", "G");
    final var gradle =
        FakeGradle.install(project)
            .testCount(A, 5)
            .testCount(B, 4)
            .testCount(C, 3)
            .testCount("app.DTest", 3)
            .testCount("app.ETest", 2)
            .testCount("app.FTest", 2);
    change(project, "A", "B", "C", "D", "E", "F", "G");

    burnIn(project, "--shard=1/2", "--repeat=1");
    burnIn(project, "--shard=2/2", "--repeat=1");

    // Two lists and two repetitions, in turn.
    var runs = gradle.repetitions();
    assertThat(runs.get(0)).containsExactly(A, "app.DTest", "app.FTest");
    assertThat(runs.get(2)).containsExactly(B, C, "app.ETest", "app.GTest");
  }

  @Test
  void runsNothingForShardsBeyondTheNumberOfClasses() {
    var project = projectWithTests("A", "B");
    final var gradle = FakeGradle.install(project);
    change(project, "A", "B");

    assertThat(burnIn(project, "--shard=5/5")).isEqualTo(BurnIn.PASSED);

    assertThat(gradle.calls()).hasSize(1);
    assertThat(messages).last().asString().contains("Shard 5/5 has nothing to run");
  }

  @ParameterizedTest
  @ValueSource(strings = {"3/2", "0/2", "a/b", "1/0", "1.5/2", "1/2/3", ""})
  void rejectsAnInvalidShardBeforeAnyAnalysis(String shard) {
    // The folder holds no config file and no repository, so any later step would fail differently.
    assertThat(BurnIn.run(folder, environment, "--shard=" + shard)).isEqualTo(BurnIn.FAILED);

    assertThat(messages)
        .singleElement()
        .asString()
        .contains("Invalid shard '%s'".formatted(shard), "i/n");
  }

  // --- List only ---

  @Test
  void writesTheSelectionAndStopsWhenOnlyListing() throws IOException {
    var project = projectWithTests("A", "B");
    final var gradle = FakeGradle.install(project).testCount(B, 0);
    change(project, "A", "B");

    assertThat(burnIn(project, "--list")).isEqualTo(BurnIn.PASSED);

    assertThat(gradle.calls()).hasSize(1);
    assertThat(selection(project)).containsExactly(":api " + A);
  }

  @Test
  void replacesTheSelectionOfAnEarlierRun() throws IOException {
    var project = projectWithTests("A");
    FakeGradle.install(project);
    project.commitAndBranch().write("build/burn-in/selection.txt", ":api " + A);

    burnIn(project);

    assertThat(selection(project)).isEmpty();
  }

  // --- Tests that need a server ---

  @Test
  void leavesOutTestsWhoseServerIsDown() throws IOException {
    var project = projectWithServerTests();
    final var gradle = FakeGradle.install(project);
    change(project, "A");
    project.append("e2e/src/test/java/app/E2eTest.java", "// edited\n");
    environment.put(BASE_URL, "http://localhost:" + unusedPort());

    assertThat(burnIn(project)).isEqualTo(BurnIn.PASSED);

    assertThat(gradle.repetitions()).containsOnly(List.of(A)).hasSize(3);
    assertThat(warnings()).singleElement().asString().contains("no server answers at", E2E);
    assertThat(messages).last().asString().contains("It left out 1 test class that needs a server");
  }

  @Test
  void saysThatNothingRanWhenEveryTestNeedsTheMissingServer() {
    var project = projectWithServerTests();
    final var gradle = FakeGradle.install(project);
    project.commitAndBranch().append("e2e/src/test/java/app/E2eTest.java", "// edited\n");

    assertThat(burnIn(project)).isEqualTo(BurnIn.PASSED);

    assertThat(gradle.calls()).hasSize(1);
    assertThat(warnings()).hasSize(2).first().asString().contains("BASE_URL is not set");
    assertThat(messages).last().isEqualTo("warning: Burn-in ran no test.");
  }

  @Test
  void failsWithoutTheServerWhenItIsRequired() {
    var project = projectWithServerTests();
    final var gradle = FakeGradle.install(project);
    project.commitAndBranch().append("e2e/src/test/java/app/E2eTest.java", "// edited\n");

    assertThat(burnIn(project, "--require-server")).isEqualTo(BurnIn.FAILED);

    assertThat(gradle.calls()).hasSize(1);
    assertThat(messages).last().asString().contains("need a server", E2E);
  }

  @Test
  void repeatsTestsWhoseServerAnswersWithAnyStatus() throws IOException {
    var project = projectWithServerTests();
    final var gradle = FakeGradle.install(project);
    project.commitAndBranch().append("e2e/src/test/java/app/E2eTest.java", "// edited\n");
    // Without a handler every request gets 404.
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.start();
    environment.put(BASE_URL, "http://localhost:" + server.getAddress().getPort());

    assertThat(burnIn(project, "--require-server")).isEqualTo(BurnIn.PASSED);

    assertThat(gradle.repetitions()).containsOnly(List.of(E2E)).hasSize(3);
  }

  // --- Setup ---

  @Test
  void namesTheMissingConfigFileAndTheMissingWrapper() {
    var project = projectWithTests("A");
    change(project, "A");

    assertThat(burnIn(project, "--config=config/other.json")).isEqualTo(BurnIn.FAILED);
    assertThat(messages).last().asString().contains("config/other.json does not exist");

    assertThat(burnIn(project)).isEqualTo(BurnIn.FAILED);
    assertThat(messages).last().asString().contains("no Gradle wrapper");
  }

  private int burnIn(FixtureProject project, String... arguments) {
    return BurnIn.run(project.root(), environment, arguments);
  }

  private List<String> warnings() {
    return messages.stream().filter(message -> message.startsWith("warning: ")).toList();
  }

  private FixtureProject projectWithTests(String... names) {
    var project = FixtureProject.create(folder);
    Stream.of(names).forEach(name -> project.javaClass("api/src/test/java", name + "Test", ""));
    return project
        .write(CONFIG, "{ \"modules\": [{ \"name\": \":api\", \"folder\": \"api\" }] }")
        .compile("api");
  }

  private FixtureProject projectWithServerTests() {
    return projectWithTests("A")
        .javaClass("e2e/src/test/java", "E2eTest", "")
        .write(
            CONFIG,
            """
            {
              "modules": [
                { "name": ":api", "folder": "api" },
                { "name": ":e2e", "folder": "e2e", "needsServer": true }
              ]
            }
            """)
        .compile("e2e");
  }

  private static void change(FixtureProject project, String... names) {
    project.commitAndBranch();
    edit(project, Stream.of(names).map(name -> name + "Test").toArray(String[]::new));
  }

  private static void edit(FixtureProject project, String... classes) {
    for (var name : classes) {
      project.append("api/src/test/java/app/" + name + ".java", "// edited\n");
    }
  }

  private static List<String> selection(FixtureProject project) throws IOException {
    return Files.readAllLines(project.root().resolve("build/burn-in/selection.txt"));
  }

  private static int unusedPort() throws IOException {
    try (var socket = new ServerSocket(0)) {
      return socket.getLocalPort();
    }
  }
}

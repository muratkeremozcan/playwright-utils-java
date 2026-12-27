package io.github.muratkeremozcan.playwrightutils.log;

import static io.github.muratkeremozcan.playwrightutils.log.Log.log;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.DynamicContainer.dynamicContainer;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.Timeout.ThreadMode;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.platform.testkit.engine.EngineTestKit;

class LogExtensionTest {

  private static final CyclicBarrier BOTH_RUNNING = new CyclicBarrier(2);

  private ConsoleCapture console;

  @TempDir private Path logs;

  @BeforeEach
  void logToFiles() {
    console = new ConsoleCapture();
    log.configure(
        LogOptions.builder()
            .file(true)
            .outputDir(logs)
            .colorize(false)
            .timestamps(false)
            .workerId(false)
            .build());
  }

  @AfterEach
  void restore() {
    console.close();
    log.configure(LogOptions.defaults());
    Loggers.reset();
  }

  @Test
  void writesParallelTestsToTheirOwnFiles() throws IOException {
    runInParallel(ParallelTests.class);

    assertThat(LogFileReader.files(logs))
        .containsExactly(
            fileOf(ParallelTests.class, "first"), fileOf(ParallelTests.class, "second"));
    assertThat(entriesOf(ParallelTests.class, "first")).isEqualTo(numbered("first"));
    assertThat(entriesOf(ParallelTests.class, "second")).isEqualTo(numbered("second"));
  }

  @Test
  void prefixesParallelTestsWithDifferentWorkers() throws IOException {
    log.configure(LogOptions.builder().workerId(true).build());

    runInParallel(ParallelTests.class);

    var first = workersIn("first");
    var second = workersIn("second");
    assertThat(first).hasSize(1);
    assertThat(second).hasSize(1).isNotEqualTo(first);
  }

  @Test
  void writesEveryTestToOneFileWhenConsolidated() throws IOException {
    log.configure(LogOptions.builder().consolidated(true).build());

    runInParallel(ParallelTests.class);

    assertThat(LogFileReader.files(logs)).containsExactly(sharedFile());
    var label = "[LogExtensionTest.ParallelTests.";
    assertThat(LogFileReader.entries(sharedFile()))
        .containsExactlyInAnyOrderElementsOf(
            Stream.concat(
                    numbered("first").stream().map(entry -> label + "first] " + entry),
                    numbered("second").stream().map(entry -> label + "second] " + entry))
                .toList());
  }

  @Test
  void leavesOneReadableFileNamedAfterTheTest() throws IOException {
    run(SampleTest.class);

    var file = fileOf(SampleTest.class, "createsMovie");
    assertThat(LogFileReader.files(logs)).containsExactly(file);
    assertThat(Files.readAllLines(file).get(1))
        .isEqualTo("Test: " + SampleTest.class.getName().replace('$', '.') + ".createsMovie");
    var entries =
        LogFileReader.entries(file).stream()
            .map(entry -> entry.replaceAll("\\d+ ms", "N ms"))
            .toList();
    assertThat(entries)
        .containsExactly(
            "set up",
            "==== Create a movie ====",
            "==== Send the request ====",
            "sent by a feature",
            "==== Send the request (done in N ms) ====",
            "==== Create a movie (done in N ms) ====",
            "clean up");
  }

  @Test
  void keepsTestsThatRunInsideAnotherOutOfItsFile() throws IOException {
    run(InterruptedTest.class);

    assertThat(entriesOf(InterruptedTest.class, "waits")).containsExactly("before", "after");
    assertThat(entriesOf(StolenTest.class, "runsMeanwhile")).containsExactly("stolen");
    assertThat(LogFileReader.entries(sharedFile())).containsExactly("stolen class");
  }

  @Test
  void keepsPooledThreadsOutOfTheNextTestsFile() throws IOException {
    run(PoolTests.class);

    assertThat(entriesOf(PoolTests.class, "first")).containsExactly("first test");
    assertThat(entriesOf(PoolTests.class, "second")).containsExactly("second test");
    assertThat(LogFileReader.entries(sharedFile())).containsExactly("first pool", "second pool");
  }

  @Test
  void followsTestsThatTimeoutsMoveToAnotherThread() throws IOException {
    log.configure(LogOptions.builder().workerId(true).build());

    run(SeparateThreadTest.class);

    var entries = entriesOf(SeparateThreadTest.class, "runsElsewhere");
    assertThat(entries).hasSize(2);
    assertThat(entries.stream().map(entry -> entry.split(" ")[0]).distinct()).hasSize(1);
  }

  @Test
  void givesEachInvocationItsOwnFile() throws IOException {
    run(InvocationTests.class);

    assertThat(entriesOf(InvocationTests.class, "dynamic-same-name")).containsExactly("dynamic 1");
    assertThat(entriesOf(InvocationTests.class, "dynamic-same-name-2"))
        .containsExactly("dynamic 2");
    assertThat(entriesOf(InvocationTests.class, "parameterized-1-a-b")).containsExactly("a/b");
    assertThat(entriesOf(InvocationTests.class, "parameterized-2-c")).containsExactly("c");
    assertThat(LogFileReader.files(logs)).hasSize(4);
  }

  @Test
  void namesDynamicTestsInsideContainers() throws IOException {
    run(ContainerTests.class);

    assertThat(LogFileReader.files(logs))
        .containsExactly(
            fileOf(ContainerTests.class, "grouped-first"),
            fileOf(ContainerTests.class, "grouped-second"));
    assertThat(entriesOf(ContainerTests.class, "grouped-first")).containsExactly("in first");
    assertThat(entriesOf(ContainerTests.class, "grouped-second")).containsExactly("in second");
  }

  @Test
  void labelsDynamicTestsInsideContainersWhenConsolidated() throws IOException {
    log.configure(LogOptions.builder().consolidated(true).build());

    run(ContainerTests.class);

    assertThat(LogFileReader.entries(sharedFile()))
        .containsExactly(
            "[LogExtensionTest.ContainerTests.grouped first] in first",
            "[LogExtensionTest.ContainerTests.grouped second] in second");
  }

  @Test
  void separatesOverloadedMethods() throws IOException {
    run(OverloadedTests.class);

    assertThat(
            Stream.concat(
                entriesOf(OverloadedTests.class, "same").stream(),
                entriesOf(OverloadedTests.class, "same-2").stream()))
        .containsExactlyInAnyOrder("without parameter", "with parameter");
  }

  @Test
  void replacesTheFileOfAnEarlierRun() throws IOException {
    var file = fileOf(StolenTest.class, "runsMeanwhile");
    Files.createDirectories(folderOf(StolenTest.class));
    Files.writeString(file, "from an earlier run");

    run(StolenTest.class);

    assertThat(Files.readString(file)).doesNotContain("earlier").contains("stolen");
  }

  private static void run(Class<?> testClass) {
    execute(EngineTestKit.engine("junit-jupiter"), testClass);
  }

  private static void runInParallel(Class<?> testClass) {
    execute(
        EngineTestKit.engine("junit-jupiter")
            .configurationParameter("junit.jupiter.execution.parallel.enabled", "true")
            .configurationParameter("junit.jupiter.execution.parallel.mode.default", "concurrent")
            .configurationParameter("junit.jupiter.execution.parallel.config.strategy", "fixed")
            .configurationParameter(
                "junit.jupiter.execution.parallel.config.fixed.parallelism", "2"),
        testClass);
  }

  private static void execute(EngineTestKit.Builder engine, Class<?> testClass) {
    engine
        .selectors(selectClass(testClass))
        .execute()
        .allEvents()
        .assertStatistics(stats -> stats.failed(0).aborted(0));
  }

  private Path fileOf(Class<?> testClass, String name) {
    return folderOf(testClass).resolve(name + ".log");
  }

  private Path folderOf(Class<?> testClass) {
    return logs.resolve(LocalDate.now().toString()).resolve(testClass.getName().replace('$', '.'));
  }

  private Path sharedFile() {
    return logs.resolve(LocalDate.now().toString()).resolve("test-logs.log");
  }

  private List<String> entriesOf(Class<?> testClass, String name) throws IOException {
    return LogFileReader.entries(fileOf(testClass, name));
  }

  private List<String> workersIn(String name) throws IOException {
    return entriesOf(ParallelTests.class, name).stream()
        .map(entry -> entry.split(" ")[0])
        .distinct()
        .toList();
  }

  private static List<String> numbered(String name) {
    return IntStream.range(0, 20).mapToObj(number -> name + " " + number).toList();
  }

  @Tag("fixture")
  @ExtendWith(LogExtension.class)
  static class ParallelTests {

    @Test
    void first() throws Exception {
      logInTurns("first");
    }

    @Test
    void second() throws Exception {
      logInTurns("second");
    }

    private static void logInTurns(String name) throws Exception {
      for (var entry : numbered(name)) {
        // Both tests must be running, so their entries interleave.
        BOTH_RUNNING.await(30, TimeUnit.SECONDS);
        log.info(entry);
      }
    }
  }

  @Tag("fixture")
  @ExtendWith(LogExtension.class)
  static class SampleTest {

    @BeforeEach
    void setUp() {
      log.info("set up");
    }

    @AfterEach
    void cleanUp() {
      log.info("clean up");
    }

    @Test
    void createsMovie() {
      log.step(
          "Create a movie",
          () -> log.step("Send the request", () -> Loggers.get().info("sent by a feature")));
    }
  }

  @Tag("fixture")
  @ExtendWith(LogExtension.class)
  static class InterruptedTest {

    @Test
    void waits() {
      log.info("before");
      // JUnit's fork-join workers do this to a test that blocks.
      run(StolenTest.class);
      log.info("after");
    }
  }

  @Tag("fixture")
  @ExtendWith(LogExtension.class)
  static class StolenTest {

    @BeforeAll
    static void prepare() {
      log.info("stolen class");
    }

    @Test
    void runsMeanwhile() {
      log.info("stolen");
    }
  }

  @Tag("fixture")
  @ExtendWith(LogExtension.class)
  @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
  static class PoolTests {

    private static ExecutorService pool;

    @BeforeAll
    static void startPool() {
      pool = Executors.newSingleThreadExecutor();
    }

    @Test
    @Order(1)
    void first() throws Exception {
      logFromBoth("first");
    }

    @Test
    @Order(2)
    void second() throws Exception {
      logFromBoth("second");
      pool.shutdown();
    }

    private static void logFromBoth(String name) throws Exception {
      log.info(name + " test");
      pool.submit(() -> log.info(name + " pool")).get();
    }
  }

  @Tag("fixture")
  @ExtendWith(LogExtension.class)
  static class SeparateThreadTest {

    private Thread setUpThread;

    @BeforeEach
    void setUp() {
      setUpThread = Thread.currentThread();
      log.info("set up");
    }

    @Test
    @Timeout(value = 30, threadMode = ThreadMode.SEPARATE_THREAD)
    void runsElsewhere() {
      assertThat(Thread.currentThread()).isNotSameAs(setUpThread);
      log.info("elsewhere");
    }
  }

  @Tag("fixture")
  @ExtendWith(LogExtension.class)
  static class InvocationTests {

    @ParameterizedTest
    @ValueSource(strings = {"a/b", "c"})
    void parameterized(String value) {
      log.info(value);
    }

    @TestFactory
    Stream<DynamicTest> dynamic() {
      return Stream.of(1, 2)
          .map(number -> dynamicTest("same name", () -> log.info("dynamic " + number)));
    }
  }

  @Tag("fixture")
  @ExtendWith(LogExtension.class)
  static class ContainerTests {

    @TestFactory
    DynamicContainer grouped() {
      var tests =
          Stream.of("first", "second").map(name -> dynamicTest(name, () -> log.info("in " + name)));
      // Nested containers show that the depth does not matter.
      return dynamicContainer("outer", Stream.of(dynamicContainer("inner", tests)));
    }
  }

  @Tag("fixture")
  @ExtendWith(LogExtension.class)
  static class OverloadedTests {

    @Test
    void same() {
      log.info("without parameter");
    }

    @Test
    void same(TestInfo info) {
      assertThat(info).isNotNull();
      log.info("with parameter");
    }
  }
}

package io.github.muratkeremozcan.playwrightutils.burnin;

import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Selects the affected tests and runs them again and again. */
final class BurnInRunner {

  /** Where the runner keeps its reports, relative to the project root. */
  static final String WORK_FOLDER = "build/burn-in";

  /** The file in the work folder that names the tests of this run, for scripts to read. */
  static final String SELECTION_FILE = "selection.txt";

  private static final String BASE_URL = "BASE_URL";

  private final Path workFolder;
  private final Map<String, String> environment;
  private final BurnInArguments arguments;
  private final BurnInConfig config;
  private final BurnInOptions options;
  private final GradleLauncher gradle;

  BurnInRunner(
      Path projectRoot,
      Map<String, String> environment,
      BurnInArguments arguments,
      BurnInConfig config) {
    this.workFolder = projectRoot.resolve(WORK_FOLDER);
    this.environment = Map.copyOf(environment);
    this.arguments = arguments;
    this.config = config;
    this.options = config.options(projectRoot, arguments.base());
    this.gradle = new GradleLauncher(projectRoot, workFolder, this.environment);
  }

  /** Returns false when a repetition failed. */
  boolean run() {
    recreateWorkFolder();
    var tests = select();
    writeSelection(tests);
    if (tests.isEmpty() || arguments.list()) {
      return true;
    }
    var reachable = withoutMissingServer(tests);
    if (reachable.isEmpty()) {
      Loggers.get().warning("Burn-in ran no test.");
      return true;
    }
    return repeat(reachable, tests.size() - reachable.size());
  }

  /** Returns the test classes that hold something to run, limited to the shard. */
  private List<AffectedTest> select() {
    var selection = new BurnInAnalyzer(options, environment).analyze();
    var affected = selection.tests();
    Loggers.get()
        .info(
            "%s changed against %s"
                .formatted(count(selection.changedFiles().size(), "file"), options.baseBranch()));
    if (affected.isEmpty()) {
      Loggers.get().success("The change affects no test. There is nothing to burn in.");
      return List.of();
    }

    var report = gradle.list(affected);
    var testCounts = new LinkedHashMap<AffectedTest, Integer>();
    var empty = new ArrayList<AffectedTest>();
    for (var test : affected) {
      var tests = report.of(test).tests();
      if (tests > 0) {
        testCounts.put(test, tests);
      } else {
        empty.add(test);
      }
    }
    if (!empty.isEmpty()) {
      Loggers.get()
          .warning(
              ("Burn-in leaves out %s, because the test task of the module finds no test there."
                      + " A tag may exclude them all, or the class is abstract:%s")
                  .formatted(
                      count(empty.size(), "affected class", "affected classes"), lines(empty)));
    }
    var runnable = List.copyOf(testCounts.keySet());
    if (runnable.isEmpty()) {
      Loggers.get().warning("Burn-in ran no test, because no affected class holds one to run.");
      return List.of();
    }

    var selected =
        arguments.shard().map(shard -> shard.select(runnable, testCounts)).orElse(runnable);
    announce(selected, testCounts);
    return selected;
  }

  private void announce(List<AffectedTest> selected, Map<AffectedTest, Integer> testCounts) {
    var tests = selected.stream().mapToInt(testCounts::get).sum();
    var all = testCounts.values().stream().mapToInt(Integer::intValue).sum();
    var part = arguments.shard().map(shard -> "Shard " + shard).orElse("Burn-in");
    if (selected.isEmpty()) {
      Loggers.get()
          .success(
              "%s has nothing to run, because only %s to share out."
                  .formatted(part, count(testCounts.size(), "test class is", "test classes are")));
      return;
    }
    Loggers.get()
        .info(
            "%s covers %d of %s with %d of %s:%s"
                .formatted(
                    part,
                    selected.size(),
                    count(testCounts.size(), "affected test class", "affected test classes"),
                    tests,
                    count(all, "test"),
                    lines(selected)));
  }

  private List<AffectedTest> withoutMissingServer(List<AffectedTest> tests) {
    var modules = config.modulesWithServer();
    var needServer = tests.stream().filter(test -> modules.contains(test.module())).toList();
    if (needServer.isEmpty()) {
      return tests;
    }
    var url = environment.getOrDefault(BASE_URL, "");
    if (!url.isBlank() && ServerCheck.answers(url)) {
      return tests;
    }
    var problem = url.isBlank() ? BASE_URL + " is not set" : "no server answers at " + url;
    if (arguments.requireServer()) {
      throw new BurnInException(
          "The selected tests need a server, but %s:%s".formatted(problem, lines(needServer)));
    }
    Loggers.get()
        .warning(
            "Burn-in leaves out %s, because %s. Start the server and run again to cover them:%s"
                .formatted(
                    count(needServer.size(), "test class", "test classes"),
                    problem,
                    lines(needServer)));
    return tests.stream().filter(test -> !modules.contains(test.module())).toList();
  }

  /** Runs every repetition, even after a failure, to show how often the tests fail. */
  private boolean repeat(List<AffectedTest> tests, int leftOut) {
    var repeat = arguments.repeat().orElse(config.repeat());
    var failures = new ArrayList<String>();
    var executions = new LinkedHashMap<AffectedTest, Integer>();
    tests.forEach(test -> executions.put(test, 0));

    for (var repetition = 1; repetition <= repeat; repetition++) {
      Loggers.get().step("Repetition %d of %d".formatted(repetition, repeat));
      var run = gradle.run("repetition-" + repetition, tests);
      tests.forEach(test -> executions.merge(test, run.report().of(test).executed(), Integer::sum));
      if (!run.passed()) {
        failures.add("Repetition %d: %s".formatted(repetition, reason(tests, run.report())));
      }
    }

    if (!failures.isEmpty()) {
      Loggers.get()
          .error(
              "Burn-in failed in %d of %s:%s%nReports are in %s"
                  .formatted(
                      failures.size(), count(repeat, "repetition"), lines(failures), workFolder));
      return false;
    }
    var neverRan = tests.stream().filter(test -> executions.get(test) == 0).toList();
    warnAboutSkipped(neverRan);
    if (neverRan.size() == tests.size()) {
      Loggers.get().warning("Burn-in ran no test.");
      return true;
    }
    Loggers.get()
        .success(
            "Burn-in passed: %s, %s, %s.%s"
                .formatted(
                    count(tests.size() - neverRan.size(), "test class", "test classes"),
                    count(repeat, "repetition"),
                    count(sum(executions.values()), "test execution"),
                    leftOut == 0
                        ? ""
                        : " It left out %s that %s a server."
                            .formatted(
                                count(leftOut, "test class", "test classes"),
                                leftOut == 1 ? "needs" : "need")));
    return true;
  }

  private static String reason(List<AffectedTest> tests, TestReport report) {
    var failed =
        tests.stream()
            .filter(test -> report.of(test).failed() > 0)
            .map(AffectedTest::className)
            .collect(Collectors.joining(", "));
    return failed.isEmpty() ? "Gradle failed without a failed test, see its output" : failed;
  }

  private static void warnAboutSkipped(List<AffectedTest> tests) {
    if (!tests.isEmpty()) {
      Loggers.get()
          .warning(
              "Every test of %s was skipped in every repetition:%s"
                  .formatted(count(tests.size(), "class", "classes"), lines(tests)));
    }
  }

  private void recreateWorkFolder() {
    try {
      if (Files.exists(workFolder)) {
        try (Stream<Path> files = Files.walk(workFolder)) {
          for (var file : files.sorted(Comparator.reverseOrder()).toList()) {
            Files.delete(file);
          }
        }
      }
      Files.createDirectories(workFolder);
    } catch (IOException e) {
      throw new BurnInException("Could not clear %s".formatted(workFolder), e);
    }
  }

  private void writeSelection(List<AffectedTest> tests) {
    var file = workFolder.resolve(SELECTION_FILE);
    try {
      Files.write(file, tests.stream().map(BurnInRunner::line).toList());
    } catch (IOException e) {
      throw new BurnInException("Could not write %s".formatted(file), e);
    }
  }

  private static String line(AffectedTest test) {
    return test.module() + " " + test.className();
  }

  private static String lines(Collection<?> items) {
    return items.stream()
        .map(item -> item instanceof AffectedTest test ? line(test) : item)
        .map("%n  %s"::formatted)
        .collect(Collectors.joining());
  }

  private static int sum(Collection<Integer> values) {
    return values.stream().mapToInt(Integer::intValue).sum();
  }

  private static String count(int count, String noun) {
    return count(count, noun, noun + "s");
  }

  private static String count(int count, String one, String many) {
    return count + " " + (count == 1 ? one : many);
  }
}

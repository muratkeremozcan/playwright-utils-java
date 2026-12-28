package io.github.muratkeremozcan.playwrightutils.burnin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Starts the Gradle wrapper of a project for chosen test classes. */
final class GradleLauncher {

  private static final String INIT_SCRIPT = "burn-in.init.gradle";

  private final Path projectRoot;
  private final Path workFolder;
  private final Map<String, String> environment;

  GradleLauncher(Path projectRoot, Path workFolder, Map<String, String> environment) {
    this.projectRoot = projectRoot;
    this.workFolder = workFolder;
    this.environment = environment;
  }

  /** Counts the tests that Gradle would run, without running them. */
  TestReport list(List<AffectedTest> tests) {
    var log = workFolder.resolve("list.log");
    var run =
        start("list", tests, List.of("--test-dry-run"), ProcessBuilder.Redirect.to(log.toFile()));
    if (!run.passed()) {
      throw new BurnInException("Gradle could not list the tests:%n%s".formatted(read(log)));
    }
    return run.report();
  }

  /** Runs the tests once and shows Gradle's output. */
  Run run(String name, List<AffectedTest> tests) {
    return start(name, tests, List.of(), ProcessBuilder.Redirect.INHERIT);
  }

  private Run start(
      String name,
      List<AffectedTest> tests,
      List<String> testOptions,
      ProcessBuilder.Redirect output) {
    var reports = workFolder.resolve(name);
    var command =
        new ArrayList<>(
            List.of(
                wrapper().toString(),
                "--init-script",
                initScript().toString(),
                "-PburnInReports=" + reports,
                // One failing module must not hide the results of the others.
                "--continue"));

    var classNames = new TreeMap<String, List<String>>();
    for (var test : tests) {
      classNames.computeIfAbsent(test.module(), module -> new ArrayList<>()).add(test.className());
    }
    var reportFolders = new TreeMap<String, Path>();
    classNames.forEach((module, names) -> {
      var task = (":".equals(module) ? "" : module) + ":test";
      command.add(task);
      // Unchanged tests would otherwise count as up to date, or come from the build cache.
      command.add("--rerun");
      command.addAll(testOptions);
      names.forEach(className -> command.addAll(List.of("--tests", className)));
      reportFolders.put(
          module, reports.resolve(task.substring(1).replace(':', '/')).resolve("xml"));
    });
    return new Run(execute(command, output) == 0, TestReport.read(reportFolders));
  }

  private Path wrapper() {
    var windows = System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows");
    var wrapper = projectRoot.resolve(windows ? "gradlew.bat" : "gradlew");
    if (!Files.isRegularFile(wrapper)) {
      throw new BurnInException(
          "There is no Gradle wrapper at %s. Run burn-in from the root folder of the project."
              .formatted(wrapper));
    }
    return wrapper;
  }

  private Path initScript() {
    var script = workFolder.resolve(INIT_SCRIPT);
    try (var source = GradleLauncher.class.getResourceAsStream(INIT_SCRIPT)) {
      if (source == null) {
        throw new BurnInException("The library misses its resource " + INIT_SCRIPT);
      }
      Files.write(script, source.readAllBytes());
      return script;
    } catch (IOException e) {
      throw new BurnInException("Could not write %s".formatted(script), e);
    }
  }

  /** Passes each argument to the process as it is. No shell reads the class names. */
  private int execute(List<String> command, ProcessBuilder.Redirect output) {
    var builder =
        new ProcessBuilder(command)
            .directory(projectRoot.toFile())
            .redirectInput(ProcessBuilder.Redirect.INHERIT)
            .redirectOutput(output);
    if (output.equals(ProcessBuilder.Redirect.INHERIT)) {
      builder.redirectError(output);
    } else {
      builder.redirectErrorStream(true);
    }
    builder.environment().clear();
    builder.environment().putAll(environment);
    try {
      var process = builder.start();
      try {
        return process.waitFor();
      } finally {
        process.destroy();
      }
    } catch (IOException e) {
      throw new BurnInException("Could not start %s".formatted(command.getFirst()), e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new BurnInException("Interrupted while Gradle ran the tests", e);
    }
  }

  private static String read(Path log) {
    try {
      return Files.readString(log, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new BurnInException("Could not read %s".formatted(log), e);
    }
  }

  /** The outcome of one Gradle run. */
  record Run(boolean passed, TestReport report) {}
}

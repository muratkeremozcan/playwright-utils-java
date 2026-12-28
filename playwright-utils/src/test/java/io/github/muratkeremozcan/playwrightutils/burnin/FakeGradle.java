package io.github.muratkeremozcan.playwrightutils.burnin;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Stands in for the Gradle wrapper of a fixture project. It records its arguments and writes the
 * reports that Gradle would write. A class holds one test unless {@link #testCount} says otherwise.
 */
final class FakeGradle {

  private static final String SCRIPT =
      """
      #!/bin/sh
      cd "$(dirname "$0")" || exit 9
      mkdir -p build/calls
      touch build/counts build/failing build/skipped build/broken
      printf '%s\\n' "$@" > "build/calls/$(ls build/calls | wc -l | tr -d ' ')"

      for argument in "$@"; do
        case "$argument" in
          -PburnInReports=*) reports="${argument#*=}" ;;
          --test-dry-run) dry_run=true ;;
        esac
      done
      run="${reports##*/}"
      if grep -qx "$run" build/broken; then
        echo "the build is broken"
        exit 1
      fi

      status=0
      for argument in "$@"; do
        if [ "$previous" = --tests ]; then
          count="$(sed -n "s/^$argument //p" build/counts)"
          result=
          if [ "$dry_run" ] || grep -qx "$argument" build/skipped; then
            result='<skipped/>'
          elif grep -qx "$run $argument" build/failing; then
            result='<failure message="flaky"/>'
            status=1
          fi
          if [ "${count:-1}" -gt 0 ]; then
            {
              echo '<testsuite name="A display name">'
              for number in $(seq "${count:-1}"); do
                echo "<testcase name='$number' classname='$argument\\$Inner'>$result</testcase>"
              done
              echo '</testsuite>'
            } > "$folder/TEST-$argument.xml"
          fi
        fi
        case "$argument" in
          :*:test)
            folder="$reports/$(echo "${argument#:}" | tr : /)/xml"
            mkdir -p "$folder"
            ;;
        esac
        previous="$argument"
      done
      exit "$status"
      """;

  private final FixtureProject project;

  private FakeGradle(FixtureProject project) {
    this.project = project;
  }

  static FakeGradle install(FixtureProject project) {
    project.write("gradlew", SCRIPT);
    assertThat(project.root().resolve("gradlew").toFile().setExecutable(true)).isTrue();
    return new FakeGradle(project);
  }

  FakeGradle testCount(String className, int tests) {
    return add("build/counts", className + " " + tests);
  }

  FakeGradle failsIn(int repetition, String className) {
    return add("build/failing", "repetition-" + repetition + " " + className);
  }

  FakeGradle skips(String className) {
    return add("build/skipped", className);
  }

  /** Makes a run end before it starts a test. */
  FakeGradle breaks(String run) {
    return add("build/broken", run);
  }

  /** Returns the arguments of every call, in order. */
  List<List<String>> calls() {
    var folder = project.root().resolve("build/calls");
    if (!Files.isDirectory(folder)) {
      return List.of();
    }
    try (Stream<Path> files = Files.list(folder)) {
      var calls = new ArrayList<List<String>>();
      var count = files.count();
      for (var number = 0; number < count; number++) {
        calls.add(Files.readAllLines(folder.resolve(Integer.toString(number))));
      }
      return calls;
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }

  /** Returns the test classes that each repetition was given. The first call only lists. */
  List<List<String>> repetitions() {
    return calls().stream()
        .skip(1)
        .map(call -> call.stream().filter(argument -> argument.startsWith("app.")).toList())
        .toList();
  }

  private FakeGradle add(String file, String line) {
    var path = project.root().resolve(file);
    try {
      project.write(file, (Files.exists(path) ? Files.readString(path) : "") + line + "\n");
      return this;
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }
}

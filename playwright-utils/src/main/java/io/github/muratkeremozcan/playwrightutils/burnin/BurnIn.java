package io.github.muratkeremozcan.playwrightutils.burnin;

import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.nio.file.Path;
import java.util.Map;

/**
 * Repeats the tests that a change can affect. Run it from the root folder of a Gradle project,
 * after compiling every module. It starts Gradle itself, so it must not run inside a Gradle task:
 * the inner build would wait for the outer one.
 */
public final class BurnIn {

  static final int PASSED = 0;
  static final int FAILED = 1;

  private BurnIn() {}

  /**
   * Runs burn-in and ends the JVM. The exit code is 0 when every repetition passed or nothing had
   * to run, and 1 otherwise.
   *
   * @param arguments any of {@code --base=<branch>}, {@code --shard=<i/n>}, {@code
   *     --repeat=<count>}, {@code --config=<file>}, {@code --list} and {@code --require-server}
   */
  public static void main(String[] arguments) {
    System.exit(run(Path.of(""), System.getenv(), arguments));
  }

  static int run(Path projectRoot, Map<String, String> environment, String... arguments) {
    try {
      // Parsed before anything else, so that a wrong value fails at once.
      var parsed = BurnInArguments.parse(arguments);
      var root = projectRoot.toAbsolutePath().normalize();
      var config = BurnInConfig.read(root.resolve(parsed.config()));
      return new BurnInRunner(root, environment, parsed, config).run() ? PASSED : FAILED;
    } catch (BurnInException e) {
      Loggers.get().error("Burn-in could not run. " + e.getMessage());
      return FAILED;
    }
  }
}

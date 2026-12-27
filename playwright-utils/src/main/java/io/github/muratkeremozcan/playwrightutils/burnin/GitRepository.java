package io.github.muratkeremozcan.playwrightutils.burnin;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;

/** Asks git which files of a project changed. */
final class GitRepository {

  /**
   * Variables that point git at one repository. Git exports them to hooks, where they would
   * override the project root.
   */
  private static final List<String> REPOSITORY_VARIABLES =
      List.of(
          "GIT_DIR",
          "GIT_WORK_TREE",
          "GIT_IMPLICIT_WORK_TREE",
          "GIT_INDEX_FILE",
          "GIT_PREFIX",
          "GIT_COMMON_DIR",
          "GIT_NAMESPACE",
          "GIT_OBJECT_DIRECTORY",
          "GIT_ALTERNATE_OBJECT_DIRECTORIES",
          "GIT_SHALLOW_FILE",
          "GIT_GRAFT_FILE",
          "GIT_LITERAL_PATHSPECS");

  private final Path projectRoot;
  private final Map<String, String> environment;

  GitRepository(Path projectRoot, Map<String, String> environment) {
    this.projectRoot = projectRoot;
    this.environment = environment;
  }

  /**
   * Returns the committed, staged, unstaged and untracked changes against the base branch, relative
   * to the project root. A renamed file appears under both names.
   */
  SortedSet<String> changedFiles(String baseBranch) {
    if (!Files.isDirectory(projectRoot)) {
      throw new BurnInException("Project root %s is not a folder".formatted(projectRoot));
    }
    var prefix = run("rev-parse", "--show-prefix").stripTrailing();
    var base = commitOf(baseBranch);

    var files = new ArrayList<String>();
    files.addAll(diff(base + "...HEAD"));
    files.addAll(diff("--cached"));
    files.addAll(diff());
    files.addAll(
        split(run("ls-files", "--others", "--exclude-standard", "--full-name", "-z", "--", ":/")));

    var changed = new TreeSet<String>();
    files.forEach(file -> changed.add(relativize(prefix, file)));
    return changed;
  }

  /** Later commands take the commit id, so git never parses the branch name again. */
  private String commitOf(String baseBranch) {
    var result = execute("rev-parse", "--verify", "--quiet", baseBranch + "^{commit}");
    if (result.exitCode() != 0) {
      throw new BurnInException(
          "Base branch '%s' does not exist in the repository of %s. Fetch it or name another one."
              .formatted(baseBranch, projectRoot));
    }
    return result.output().strip();
  }

  private List<String> diff(String... arguments) {
    var command =
        new ArrayList<String>(
            List.of("diff", "--no-renames", "--no-relative", "--name-only", "-z"));
    command.addAll(List.of(arguments));
    command.add("--");
    return split(run(command.toArray(String[]::new)));
  }

  private String run(String... arguments) {
    var result = execute(arguments);
    if (result.exitCode() != 0) {
      throw new BurnInException(
          "git %s failed in %s: %s"
              .formatted(String.join(" ", arguments), projectRoot, result.error().strip()));
    }
    return result.output();
  }

  private Result execute(String... arguments) {
    var command = new ArrayList<String>(List.of("git"));
    command.addAll(List.of(arguments));
    var builder = new ProcessBuilder(command).directory(projectRoot.toFile());
    builder.environment().clear();
    builder.environment().putAll(environment);
    builder.environment().keySet().removeAll(REPOSITORY_VARIABLES);
    // Reading must not take the index lock while another git command runs.
    builder.environment().put("GIT_OPTIONAL_LOCKS", "0");

    try {
      var process = builder.start();
      try {
        // A second reader keeps git from blocking on a full error pipe.
        var error = CompletableFuture.supplyAsync(() -> read(process.getErrorStream()));
        var output = read(process.getInputStream());
        return new Result(process.waitFor(), output, error.join());
      } finally {
        process.destroy();
      }
    } catch (IOException | UncheckedIOException e) {
      throw new BurnInException("Could not run git in %s".formatted(projectRoot), e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new BurnInException("Interrupted while git ran in %s".formatted(projectRoot), e);
    }
  }

  private static String read(InputStream stream) {
    try (stream) {
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static List<String> split(String output) {
    return output.isEmpty() ? List.of() : List.of(output.split("\0"));
  }

  /** Works on text, because a file name can hold characters that the platform's paths reject. */
  private static String relativize(String prefix, String file) {
    var common = prefix;
    var ups = 0;
    while (!file.startsWith(common)) {
      common = common.substring(0, common.lastIndexOf('/', common.length() - 2) + 1);
      ups++;
    }
    return "../".repeat(ups) + file.substring(common.length());
  }

  private record Result(int exitCode, String output, String error) {}
}

package io.github.muratkeremozcan.playwrightutils.burnin;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import javax.tools.ToolProvider;

/** A git repository with Gradle-like modules, whose classes the JDK's compiler produces. */
final class FixtureProject {

  private static final String NO_FILE = "/dev/null";

  private final Path repository;
  private final Path root;

  private FixtureProject(Path repository, Path root) {
    this.repository = repository;
    this.root = root;
  }

  static FixtureProject create(Path repository) {
    return create(repository, "");
  }

  /** Creates a repository whose project root is a folder inside it. */
  static FixtureProject create(Path repository, String projectFolder) {
    try {
      var root = Files.createDirectories(repository.resolve(projectFolder));
      var project = new FixtureProject(repository, root);
      project.git("init", "--quiet", "--initial-branch=main");
      project.git("config", "user.name", "Fixture");
      project.git("config", "user.email", "fixture@example.com");
      return project.write(".gitignore", "build/\n");
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }

  Path root() {
    return root;
  }

  FixtureProject write(String file, String content) {
    try {
      var path = root.resolve(file);
      Files.createDirectories(path.resolveSibling(""));
      Files.writeString(path, content);
      return this;
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }

  /** Writes a class of the package {@code app} below a source folder, with the given body. */
  FixtureProject javaClass(String folder, String name, String body) {
    return write(
        folder + "/app/" + name + ".java",
        "package app;%npublic class %s {%n  %s%n}%n".formatted(name, body));
  }

  FixtureProject append(String file, String text) {
    try {
      Files.writeString(root.resolve(file), Files.readString(root.resolve(file)) + text);
      return this;
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }

  FixtureProject delete(String file) {
    try {
      Files.delete(root.resolve(file));
      return this;
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }

  /** Commits everything, then starts a branch for the change under test. */
  FixtureProject commitAndBranch() {
    commit();
    git("checkout", "--quiet", "-b", "change");
    return this;
  }

  FixtureProject commit() {
    git("add", "--all");
    git("commit", "--quiet", "--message", "fixture");
    return this;
  }

  /** Compiles main and test code of a module, which may use the given modules. */
  FixtureProject compile(String module, String... dependencies) {
    return compile(List.of("-g"), module, dependencies);
  }

  FixtureProject compile(List<String> options, String module, String... dependencies) {
    var main = classFolder(module, "main");
    var classpath = new ArrayList<Path>();
    for (var dependency : dependencies) {
      classpath.add(classFolder(dependency, "main"));
    }
    javac(options, root.resolve(module).resolve("src/main/java"), main, classpath);
    classpath.add(main);
    javac(
        options,
        root.resolve(module).resolve("src/test/java"),
        classFolder(module, "test"),
        classpath);
    return this;
  }

  Path classFolder(String module, String sourceSet) {
    return root.resolve(module).resolve("build/classes/java").resolve(sourceSet);
  }

  /** Returns options for modules in the standard layout, named after their folders. */
  BurnInOptions.Builder options(String... modules) {
    var options = BurnInOptions.builder().projectRoot(root);
    for (var module : modules) {
      options.module(BurnInModule.gradle(":" + module, Path.of(module)));
    }
    return options;
  }

  String git(String... arguments) {
    var command = new ArrayList<>(List.of("git"));
    command.addAll(List.of(arguments));
    try {
      var builder =
          new ProcessBuilder(command).directory(repository.toFile()).redirectErrorStream(true);
      builder.environment().clear();
      builder.environment().putAll(cleanEnvironment());
      var process = builder.start();
      var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
      assertThat(process.waitFor()).as("%s: %s", command, output).isZero();
      return output.strip();
    } catch (IOException e) {
      throw new AssertionError(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new AssertionError(e);
    }
  }

  /** Leaves out what a git hook exports and what the developer configured. */
  private static Map<String, String> cleanEnvironment() {
    var environment = new HashMap<>(System.getenv());
    environment.keySet().removeIf(name -> name.startsWith("GIT_"));
    environment.put("GIT_CONFIG_GLOBAL", NO_FILE);
    environment.put("GIT_CONFIG_NOSYSTEM", "1");
    return environment;
  }

  private static void javac(
      List<String> options, Path sourceFolder, Path classFolder, List<Path> classpath) {
    if (!Files.isDirectory(sourceFolder)) {
      return;
    }
    var compiler = ToolProvider.getSystemJavaCompiler();
    try (Stream<Path> files = Files.walk(sourceFolder);
        var manager = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
      final var sources = files.filter(file -> file.toString().endsWith(".java")).toList();
      Files.createDirectories(classFolder);
      var arguments = new ArrayList<>(options);
      arguments.addAll(List.of("-proc:none", "-d", classFolder.toString(), "-classpath"));
      arguments.add(
          String.join(
              System.getProperty("path.separator"),
              classpath.stream().map(Path::toString).toList()));
      var output = new StringWriter();
      var units = manager.getJavaFileObjectsFromPaths(sources);
      var compiled = compiler.getTask(output, manager, null, arguments, null, units).call();
      assertThat(compiled).as(output.toString()).isTrue();
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }
}

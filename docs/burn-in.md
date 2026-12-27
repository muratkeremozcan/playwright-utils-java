# Burn-in

Burn-in finds the test classes that a change can affect, so that they can be repeated before the change is merged. A flaky test then fails on the pull request that introduced it.

`BurnInAnalyzer` does the finding. It asks git which files changed against a base branch, and it follows the dependencies of the compiled classes from those files to the tests.

## Plain use

Compile main and test code of every module first. With Gradle, `./gradlew testClasses` does that.

```java
import io.github.muratkeremozcan.playwrightutils.burnin.BurnInAnalyzer;
import io.github.muratkeremozcan.playwrightutils.burnin.BurnInModule;
import io.github.muratkeremozcan.playwrightutils.burnin.BurnInOptions;
import java.nio.file.Path;

class AffectedTests {

  public static void main(String[] args) {
    var options =
        BurnInOptions.builder()
            .projectRoot(Path.of("."))
            .baseBranch("main")
            .module(BurnInModule.gradle(":client", Path.of("client")))
            .module(BurnInModule.gradle(":api-tests", Path.of("api-tests")))
            .build();

    var selection = new BurnInAnalyzer(options).analyze();

    selection
        .classNamesByModule()
        .forEach((module, classNames) -> System.out.println(module + " " + classNames));
  }
}
```

If `MovieTest` in `api-tests` uses a helper that uses a changed class of `client`, this prints `:api-tests [com.acme.MovieTest]`.

`BurnInModule.gradle` expects Gradle's standard Java layout. For any other layout, give the folders yourself. Relative folders start at the project root.

```java
import io.github.muratkeremozcan.playwrightutils.burnin.BurnInModule;
import java.nio.file.Path;
import java.util.List;

class CustomLayout {

  static final BurnInModule MODULE =
      new BurnInModule(
          ":api-tests",
          List.of(Path.of("api-tests/java")),
          List.of(Path.of("api-tests/tests")),
          List.of(Path.of("api-tests/resources")),
          List.of(
              Path.of("api-tests/build/classes/java/main"),
              Path.of("api-tests/build/classes/java/test")));
}
```

The folders are, in order: sources without tests, test sources, resources and compiled classes.

## JUnit use

The analyzer runs before the tests start and needs no JUnit extension. It selects whole top-level classes, `@Nested` classes included.

## Options

| Option | Default | Meaning |
| --- | --- | --- |
| `projectRoot` | working directory | Folder that patterns and relative module folders start at. It can be a folder inside the repository. |
| `baseBranch` | `main` | Branch, tag or commit to compare against |
| `module` | none, at least one is required | A module to analyze. Call it once per module. |
| `skipPatterns` | `**/*.md`, `docs/**`, `config/**` | Changed files to ignore. A test class that matches is never selected. |
| `testPatterns` | `**/*Test.java`, `**/*Tests.java` | Files of the test source folders that hold tests |
| `percentage` | `100` | Share of the affected tests to select, from 1 to 100, rounded up |

Your own patterns replace the defaults. A pattern is matched against the whole path from the project root, with forward slashes. `*` stands for any text without a slash, `?` for one character, and `**` for any number of folders. Braces, brackets and `!` are rejected.

With a `percentage` below 100, changed test classes are kept first, then the other affected ones in order of module and name. The same change always gives the same sample.

## Result

`analyze()` returns a `BurnInSelection`:

| Method | Holds |
| --- | --- |
| `tests()` | The selected test classes, each with its module |
| `classNamesByModule()` | The same classes, grouped by module name |
| `affectedTests()` | Every affected test class before sampling |
| `changedFiles()` | Every changed file, relative to the project root |
| `skippedFiles()` | The changed files that matched a skip pattern |
| `dependenciesRead()` | `false` when only changed test classes could be selected |

## What counts as a change

Changes are the files committed since the branch left the base branch, plus staged, unstaged and untracked files. Files that git ignores do not count.

| Change | Effect |
| --- | --- |
| Test class | The test is selected. |
| Any other class | Every test class that uses it is selected, directly or through other classes, in any module. |
| Inner class | It counts as a change of its source file. Tests that use any class of that file are selected. |
| Abstract test class | The test classes that extend or use it are selected. It cannot run by itself. |
| Constant | Tests that use it are selected, even in an annotation, where the compiler keeps only its value. The analyzer finds the class name in the source text, so a mention in a comment also counts. |
| Deleted class | Test classes that still refer to it in their compiled form are selected. After a clean build none are left, because every former user had to change too and is selected for that. |
| Deleted test class | It is not selected. |
| Renamed file | It counts as a deleted file and a new file. |
| Resource file | Tests that use a class with the file's name in a string are selected. `"data/movies.json"` matches a change of `movies.json` in any resource folder. A name put together at run time is not found. |
| `package-info.java`, `module-info.java` | Nothing is selected. |
| Any other file, such as a build script | Nothing is selected. |

The analyzer sees dependencies between classes and class names in strings, as in `@MethodSource("com.acme.Movies#all")`. It misses an implementation that a service loader or a container picks at run time, and server code that a test reaches over HTTP.

## Errors

| Situation | Outcome |
| --- | --- |
| The base branch does not exist | `BurnInException` that names it. In CI, fetch the base branch first. |
| The branches share no history | `BurnInException` with git's message. In CI, fetch the full history. |
| Git is missing, or the project root is not in a repository | `BurnInException` |
| An option is invalid | `IllegalArgumentException` from `build()` |
| A source folder has no compiled classes, or a class file is damaged | A warning. Only changed test classes are selected, and `dependenciesRead()` is `false`. |
| Some source files have no compiled class | A warning that lists them. The rest is analyzed as usual. |

The analyzer cannot tell that a compiled class is older than its source. Compile right before the analysis.

Git variables that a hook exports, such as `GIT_DIR`, are ignored. The project root alone decides which repository is read.

## Differences from TypeScript

| TypeScript | Java |
| --- | --- |
| Follows `import` statements in the sources | Follows references between compiled classes, so the code must be compiled |
| Compares commits only | Also includes staged, unstaged and untracked files |
| `burnInTestPercentage: 0.5` | `percentage(50)` |
| Samples the first tests in path order | Samples changed tests first |
| Falls back to Playwright's `--only-changed` | Falls back to the changed test classes |
| Skips `config`, `constants`, `types` and `interfaces` files by default | Skips Markdown files and the root `docs` and `config` folders. In Java, constants and interfaces hold behavior that tests rely on. |
| Patterns support braces and negation | Patterns support `*`, `**` and `?` |

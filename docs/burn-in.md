# Burn-in

Burn-in repeats the tests that a change can affect. A flaky test then fails on the pull request that introduced it.

It asks git which files changed against a base branch, follows the dependencies of the compiled classes from those files to the tests, and starts Gradle several times for the test classes it found.

## Run it

```bash
make burn-in                                    # against main, three times
make burn-in BASE=origin/main REPEAT=5
make burn-in SHARD=1/2                          # the first of two balanced parts
make burn-in LIST=true                          # name the tests and stop
make burn-in REQUIRE_BACKEND=true               # fail when tests need the backend and it is down
```

Every repetition runs, even after a failure, so the summary shows how often a test failed. The command fails when any repetition fails. When the change affects no test, it says so, starts no test and succeeds.

Burn-in runs the `test` task of each module with its settings, tags included. Gradle first lists the tests of the affected classes without running them. That list decides what happens to a class:

| Affected class | What burn-in does |
| --- | --- |
| Has tests that the `test` task runs | Repeats them |
| Has none, for example because the tag `docker` excludes them all | Names it in a warning and leaves it out |
| Has only disabled tests | Repeats the class, then names it in a warning, because nothing ran |

Run one burn-in at a time in a checkout. They share the folder `build/burn-in`.

When no test ran at all, the last line says `Burn-in ran no test`, and the command succeeds. Repeat tests tagged `docker` by hand with `./gradlew :playwright-utils:dockerTest --rerun`.

### Tests that need the backend

A module with `"needsServer": true` in the config file holds tests that call the server at `BASE_URL`. `make burn-in` sets that variable as `make test-e2e` does. Burn-in calls the server once before the first repetition, and any HTTP answer will do.

While the server is down, burn-in names these tests in a warning, leaves them out and repeats the rest. Library changes can then be burned in without a backend. With `REQUIRE_BACKEND=true` it fails, which is what CI uses. While `playwright-tests` holds no test, none is selected and no backend is needed.

### Config file

`config/burn-in.json` holds the settings:

```json
{
  "modules": [
    { "name": ":playwright-utils", "folder": "playwright-utils" },
    { "name": ":playwright-tests", "folder": "playwright-tests", "needsServer": true }
  ],
  "skipPatterns": ["**/*.md", "docs/**", "config/**"],
  "testPatterns": ["**/*Test.java", "**/*Tests.java"],
  "percentage": 100,
  "repeat": 3
}
```

| Name | Default | Meaning |
| --- | --- | --- |
| `modules` | none, at least one is required | Gradle path and folder of each module, in Gradle's standard Java layout |
| `skipPatterns`, `testPatterns`, `percentage` | see [Options](#options) | Passed to the analyzer |
| `repeat` | `3` | How often each test runs. `REPEAT` wins over it. |

An unknown name or a value of the wrong type is an error.

### Shards

Several jobs can share one burn-in. Each job gets its own `SHARD=i/n`. The parts hold whole test classes, do not overlap and together cover every affected class. They are balanced by the number of tests that Gradle lists, where a parameterized test counts once. A part without any class succeeds.

### Reports

Everything is in `build/burn-in`, which each run clears first:

| Path | Holds |
| --- | --- |
| `selection.txt` | One line for each test class of this run: module, space, class name. Classes that need a server are listed even when it is down. |
| `repetition-1`, `repetition-2`, ... | JUnit XML and HTML reports of each module |
| `list.log` | Gradle's output while it listed the tests |

### CI

`.github/workflows/burn-in.yml` runs burn-in on each pull request against its base branch. It lists the affected tests first and starts the backend only when `selection.txt` names a test of `:playwright-tests`. The checkout fetches the full history, because git needs the commit where the branches split.

### In another project

`BurnIn` is a main class of the library. It needs JDK 21, the Gradle wrapper (8.3 or newer), a config file as above, and the library's runtime class path. Compile first, then start it from the root folder of the project:

```bash
./gradlew testClasses
java -cp "$CLASS_PATH" io.github.muratkeremozcan.playwrightutils.burnin.BurnIn --base=main
```

| Argument | Default |
| --- | --- |
| `--base=<branch>` | `main` |
| `--shard=<i/n>` | all tests |
| `--repeat=<count>` | `repeat` of the config file |
| `--config=<file>` | `config/burn-in.json` |
| `--list` | off |
| `--require-server` | off |

Never start it inside a Gradle task. It starts Gradle itself, and the inner build would wait for the locks of the outer one. The `burnInLauncher` task in `playwright-utils/build.gradle` shows a way around that: it writes a start script, which runs after Gradle has ended.

## Plain use

`BurnInAnalyzer` finds the affected test classes without running them. Compile main and test code of every module first. With Gradle, `./gradlew testClasses` does that.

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

Burn-in runs before the tests start and needs no JUnit extension. It selects whole top-level classes, `@Nested` classes included.

## Options

These are the options of `BurnInOptions`.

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
| A shard, repeat count or argument is invalid | Burn-in fails before it reads the config file or asks git. |
| The config file is missing or invalid | Burn-in fails and names the file. |
| Gradle cannot list the tests | Burn-in fails and shows Gradle's output. |
| A source folder has no compiled classes, or a class file is damaged | A warning. Only changed test classes are selected, and `dependenciesRead()` is `false`. |
| Some source files have no compiled class | A warning that lists them. The rest is analyzed as usual. |

The analyzer cannot tell that a compiled class is older than its source. Compile right before the analysis.

Git variables that a hook exports, such as `GIT_DIR`, are ignored. The project root alone decides which repository is read.

## Differences from TypeScript

| TypeScript | Java |
| --- | --- |
| Follows `import` statements in the sources | Follows references between compiled classes, so the code must be compiled |
| Runs with Playwright's `--repeat-each` | Starts Gradle once for each repetition |
| Config in TypeScript | Config in JSON, with an error for unknown names |
| Reads `PW_SHARD` | Takes the shard as an argument only |
| Lists tests only for shards | Always lists them, because a tag can empty a class |
| Compares commits only | Also includes staged, unstaged and untracked files |
| `burnInTestPercentage: 0.5` | `percentage(50)` |
| Samples the first tests in path order | Samples changed tests first |
| Falls back to Playwright's `--only-changed` | Falls back to the changed test classes |
| Skips `config`, `constants`, `types` and `interfaces` files by default | Skips Markdown files and the root `docs` and `config` folders. In Java, constants and interfaces hold behavior that tests rely on. |
| Patterns support braces and negation | Patterns support `*`, `**` and `?` |

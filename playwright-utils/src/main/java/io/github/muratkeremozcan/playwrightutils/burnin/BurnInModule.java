package io.github.muratkeremozcan.playwrightutils.burnin;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * The folders of one Gradle module. Relative folders start at the project root. A folder that does
 * not exist counts as empty.
 *
 * @param name the Gradle path of the module, such as {@code :playwright-tests}
 * @param sourceFolders folders of the Java sources that hold no tests
 * @param testSourceFolders folders of the Java sources that hold the tests and their helpers
 * @param resourceFolders folders of the resource files, for main and test code
 * @param classFolders folders of the compiled classes, for main and test code
 */
public record BurnInModule(
    String name,
    List<Path> sourceFolders,
    List<Path> testSourceFolders,
    List<Path> resourceFolders,
    List<Path> classFolders) {

  /** Copies the lists and rejects missing values. */
  public BurnInModule {
    Objects.requireNonNull(name, "name");
    sourceFolders = List.copyOf(sourceFolders);
    testSourceFolders = List.copyOf(testSourceFolders);
    resourceFolders = List.copyOf(resourceFolders);
    classFolders = List.copyOf(classFolders);
  }

  /** Describes a module that uses Gradle's standard Java layout below the given folder. */
  public static BurnInModule gradle(String name, Path folder) {
    return new BurnInModule(
        name,
        List.of(folder.resolve("src/main/java")),
        List.of(folder.resolve("src/test/java")),
        List.of(folder.resolve("src/main/resources"), folder.resolve("src/test/resources")),
        List.of(
            folder.resolve("build/classes/java/main"), folder.resolve("build/classes/java/test")));
  }
}

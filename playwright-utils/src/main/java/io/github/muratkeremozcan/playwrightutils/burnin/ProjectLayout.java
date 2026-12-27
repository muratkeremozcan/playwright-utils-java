package io.github.muratkeremozcan.playwrightutils.burnin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Translates between the files of a project and the folders of its modules. */
final class ProjectLayout {

  private final Path root;
  private final List<Folder> sourceFolders = new ArrayList<>();
  private final List<Folder> resourceFolders = new ArrayList<>();
  private final List<Folder> classFolders = new ArrayList<>();

  ProjectLayout(Path projectRoot, List<BurnInModule> modules) {
    root = realPath(projectRoot);
    for (var module : modules) {
      module.sourceFolders().forEach(path -> sourceFolders.add(folder(module, path, false)));
      module.testSourceFolders().forEach(path -> sourceFolders.add(folder(module, path, true)));
      module.resourceFolders().forEach(path -> resourceFolders.add(folder(module, path, false)));
      module.classFolders().forEach(path -> classFolders.add(folder(module, path, false)));
    }
  }

  List<Folder> sourceFolders() {
    return List.copyOf(sourceFolders);
  }

  List<Folder> classFolders() {
    return List.copyOf(classFolders);
  }

  /** Returns the source file at a path relative to the project root. */
  Optional<SourceFile> sourceFile(String file) {
    if (!file.endsWith(SourceFile.EXTENSION)) {
      return Optional.empty();
    }
    return sourceFolders.stream()
        .filter(folder -> folder.contains(file))
        .findFirst()
        .map(folder -> new SourceFile(folder.module(), folder.relativize(file)));
  }

  boolean isResource(String file) {
    return resourceFolders.stream().anyMatch(folder -> folder.contains(file));
  }

  /** Returns where an existing file of a test source folder is, relative to the project root. */
  Optional<String> existingTestFile(SourceFile file) {
    return sourceFolders.stream()
        .filter(folder -> folder.holdsTests() && folder.module().equals(file.module()))
        .filter(folder -> Files.isRegularFile(folder.path().resolve(file.path())))
        .findFirst()
        .map(folder -> folder.prefix() + file.path());
  }

  private Folder folder(BurnInModule module, Path path, boolean holdsTests) {
    var folder = realPath(root.resolve(path));
    var prefix = slashed(root.relativize(folder));
    return new Folder(module.name(), folder, prefix.isEmpty() ? "" : prefix + "/", holdsTests);
  }

  /** Resolves links, so that every path has the form that git reports. */
  private static Path realPath(Path path) {
    try {
      return path.toRealPath();
    } catch (IOException e) {
      // A folder that does not exist has no real path.
      return path.toAbsolutePath().normalize();
    }
  }

  private static String slashed(Path path) {
    return path.toString().replace(path.getFileSystem().getSeparator(), "/");
  }

  /** A folder of a module. The prefix is its path below the project root, with a final slash. */
  record Folder(String module, Path path, String prefix, boolean holdsTests) {

    boolean contains(String file) {
      return file.startsWith(prefix);
    }

    String relativize(String file) {
      return file.substring(prefix.length());
    }

    /** Returns the files below this folder that have the given extension. */
    List<Path> files(String extension) throws IOException {
      if (!Files.isDirectory(path)) {
        return List.of();
      }
      try (Stream<Path> files = Files.walk(path)) {
        return files.filter(file -> file.toString().endsWith(extension)).toList();
      }
    }

    SourceFile sourceFile(Path file) {
      return new SourceFile(module, slashed(path.relativize(file)));
    }
  }
}

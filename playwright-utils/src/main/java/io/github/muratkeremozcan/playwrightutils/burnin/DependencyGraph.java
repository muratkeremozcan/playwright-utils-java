package io.github.muratkeremozcan.playwrightutils.burnin;

import io.github.muratkeremozcan.playwrightutils.burnin.ProjectLayout.Folder;
import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Which source files use which, read from the compiled classes of every module. */
final class DependencyGraph {

  private static final Pattern IDENTIFIER =
      Pattern.compile("\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*");

  private final List<CompiledClass> classes = new ArrayList<>();
  private final Map<String, Set<SourceFile>> filesByClass = new HashMap<>();
  private final Map<SourceFile, Set<SourceFile>> dependents = new HashMap<>();

  private DependencyGraph() {}

  static DependencyGraph empty() {
    return new DependencyGraph();
  }

  /**
   * Reads the graph.
   *
   * @param changed changed source files; a deleted one has no class but may still be referred to
   * @throws IOException if a source folder is not compiled, or a file cannot be read
   */
  static DependencyGraph read(ProjectLayout layout, Collection<SourceFile> changed)
      throws IOException {
    try {
      var graph = new DependencyGraph();
      for (var folder : layout.classFolders()) {
        for (var file : folder.files(".class")) {
          graph.add(folder.module(), ClassFile.read(file));
        }
      }
      changed.forEach(file -> graph.index(file.className(), file));
      graph.connectReferences();
      graph.connectSources(layout.sourceFolders());
      return graph;
    } catch (UncheckedIOException e) {
      throw new IOException(e.getMessage(), e);
    }
  }

  /** Returns the given files and every file that uses one of them, at any depth. */
  Set<SourceFile> reach(Collection<SourceFile> files) {
    var reached = new HashSet<SourceFile>(files);
    var queue = new ArrayDeque<>(files);
    while (!queue.isEmpty()) {
      for (var dependent : dependents.getOrDefault(queue.remove(), Set.of())) {
        if (reached.add(dependent)) {
          queue.add(dependent);
        }
      }
    }
    return reached;
  }

  /** Returns the files with a class that has the name of a resource file in one of its texts. */
  Set<SourceFile> filesNaming(Collection<String> resourceNames) {
    if (resourceNames.isEmpty()) {
      return Set.of();
    }
    var names = resourceNames.stream().map(Pattern::quote).collect(Collectors.joining("|"));
    var name = Pattern.compile("(?<![\\w.-])(?:" + names + ")(?![\\w-]|\\.\\w)");
    return classes.stream()
        .filter(type -> type.content().texts().stream().anyMatch(text -> name.matcher(text).find()))
        .map(CompiledClass::file)
        .collect(Collectors.toSet());
  }

  /** Returns whether the class that carries the file's name is abstract, so it cannot run. */
  boolean isAbstract(SourceFile file) {
    return classes.stream()
        .anyMatch(type ->
            type.file().equals(file)
                && type.content().name().equals(file.className())
                && type.content().isAbstract());
  }

  private void add(String module, ClassFile content) {
    var type = new CompiledClass(new SourceFile(module, content.sourcePath()), content);
    classes.add(type);
    index(content.name(), type.file());
  }

  private void index(String className, SourceFile file) {
    filesByClass.computeIfAbsent(className, name -> new HashSet<>()).add(file);
  }

  private void connect(SourceFile user, SourceFile used) {
    dependents.computeIfAbsent(used, file -> new HashSet<>()).add(user);
  }

  private void connectReferences() {
    for (var type : classes) {
      for (var reference : type.content().references()) {
        resolve(reference, type.file().module()).forEach(used -> connect(type.file(), used));
      }
    }
  }

  /** Prefers the module's own class when several modules have one with the same name. */
  private Set<SourceFile> resolve(String className, String module) {
    var files = filesByClass.getOrDefault(className, Set.of());
    var own = files.stream().filter(file -> file.module().equals(module)).toList();
    return own.isEmpty() ? files : Set.copyOf(own);
  }

  /**
   * Finds uses of constants in the sources. The compiler copies a constant into the class that uses
   * it, and for one in an annotation or a case label it leaves no reference to the origin.
   */
  private void connectSources(List<Folder> folders) throws IOException {
    var compiled = classes.stream().map(CompiledClass::file).collect(Collectors.toSet());
    var holders = constantHolders();
    var uncompiled = new ArrayList<String>();

    for (var folder : folders) {
      var sources =
          folder.files(SourceFile.EXTENSION).stream()
              .filter(path -> !folder.sourceFile(path).isDescriptor())
              .toList();
      var missing =
          sources.stream()
              .map(folder::sourceFile)
              .filter(file -> !compiled.contains(file))
              .map(file -> folder.prefix() + file.path())
              .toList();
      if (!sources.isEmpty() && missing.size() == sources.size()) {
        throw new IOException("No compiled classes for " + folder.path());
      }
      uncompiled.addAll(missing);
      for (var path : sources) {
        var text = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        connectConstants(folder.sourceFile(path), text, holders);
      }
    }

    if (!uncompiled.isEmpty()) {
      Loggers.get()
          .warning(
              "Burn-in may miss tests, because these files have no compiled class: "
                  + String.join(", ", uncompiled));
    }
  }

  private void connectConstants(
      SourceFile user, String text, Map<String, Set<SourceFile>> holders) {
    var identifiers =
        IDENTIFIER.matcher(text).results().map(MatchResult::group).collect(Collectors.toSet());
    identifiers.retainAll(holders.keySet());
    for (var identifier : identifiers) {
      for (var holder : holders.get(identifier)) {
        if (user.packageName().equals(holder.packageName())
            || text.contains(holder.packageName())) {
          connect(user, holder);
        }
      }
    }
  }

  /** Returns the files of classes that declare or inherit constants, by simple class name. */
  private Map<String, Set<SourceFile>> constantHolders() {
    var names = new HashSet<String>();
    var grew = true;
    while (grew) {
      grew = false;
      for (var type : classes) {
        var content = type.content();
        if (content.declaresConstants()
            || content.supertypes().stream().anyMatch(names::contains)) {
          grew |= names.add(content.name());
        }
      }
    }

    var holders = new HashMap<String, Set<SourceFile>>();
    for (var type : classes) {
      var name = type.content().name();
      if (names.contains(name)) {
        var simpleName = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('$')) + 1);
        holders.computeIfAbsent(simpleName, key -> new HashSet<>()).add(type.file());
      }
    }
    return holders;
  }

  private record CompiledClass(SourceFile file, ClassFile content) {}
}

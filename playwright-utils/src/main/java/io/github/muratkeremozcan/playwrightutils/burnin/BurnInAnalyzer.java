package io.github.muratkeremozcan.playwrightutils.burnin;

import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Finds the test classes that a change can affect. It compares the working tree with a base branch
 * and follows the dependencies of the compiled classes, so compile the modules first.
 */
public final class BurnInAnalyzer {

  private final BurnInOptions options;
  private final Map<String, String> environment;

  /** Creates an analyzer. */
  public BurnInAnalyzer(BurnInOptions options) {
    this(options, System.getenv());
  }

  BurnInAnalyzer(BurnInOptions options, Map<String, String> environment) {
    this.options = Objects.requireNonNull(options, "options");
    this.environment = Map.copyOf(environment);
  }

  /**
   * Selects the affected test classes. When class dependencies cannot be read, it logs a warning
   * and selects only the changed test classes.
   *
   * @throws BurnInException if the base branch does not exist, or git fails
   */
  public BurnInSelection analyze() {
    var projectRoot = options.projectRoot().toAbsolutePath().normalize();
    var changedFiles =
        new GitRepository(projectRoot, environment).changedFiles(options.baseBranch());
    var skippedFiles = changedFiles.stream().filter(options::isSkipped).toList();

    var layout = new ProjectLayout(projectRoot, options.modules());
    var changedSources = new TreeSet<SourceFile>();
    var changedResources = new TreeSet<String>();
    for (var file : changedFiles) {
      if (!options.isSkipped(file)) {
        layout.sourceFile(file).ifPresent(changedSources::add);
        if (layout.isResource(file)) {
          changedResources.add(file.substring(file.lastIndexOf('/') + 1));
        }
      }
    }

    var graph = readGraph(layout, changedSources, changedResources);
    var affected = affectedTests(layout, graph, changedSources, changedResources);
    return new BurnInSelection(
        affected.subList(0, sampleSize(affected.size())),
        affected,
        List.copyOf(changedFiles),
        skippedFiles,
        graph.isPresent());
  }

  /** Returns empty, after a warning, when the dependencies cannot be read. */
  private static Optional<DependencyGraph> readGraph(
      ProjectLayout layout, Set<SourceFile> changedSources, Set<String> changedResources) {
    if (changedSources.isEmpty() && changedResources.isEmpty()) {
      return Optional.of(DependencyGraph.empty());
    }
    try {
      return Optional.of(DependencyGraph.read(layout, changedSources));
    } catch (IOException e) {
      Loggers.get()
          .warning(
              "Burn-in selects only changed test classes, because class dependencies cannot be"
                  + " read. Compile every module first. Cause: "
                  + e.getMessage());
      return Optional.empty();
    }
  }

  /** Lists changed test classes first, so that sampling drops them last. */
  private List<AffectedTest> affectedTests(
      ProjectLayout layout,
      Optional<DependencyGraph> graph,
      Set<SourceFile> changedSources,
      Set<String> changedResources) {
    var files = new LinkedHashSet<SourceFile>(changedSources);
    graph.ifPresent(dependencies -> {
      var origins = new TreeSet<SourceFile>(changedSources);
      origins.addAll(dependencies.filesNaming(changedResources));
      files.addAll(new TreeSet<>(dependencies.reach(origins)));
      files.removeIf(dependencies::isAbstract);
    });
    return files.stream()
        .filter(file -> layout.existingTestFile(file).filter(this::isSelectable).isPresent())
        .map(file -> new AffectedTest(file.module(), file.className().replace('/', '.')))
        .toList();
  }

  private boolean isSelectable(String file) {
    return options.isTest(file) && !options.isSkipped(file);
  }

  /** Rounds up, so that a small share of a few tests still selects one. */
  private int sampleSize(int affected) {
    return Math.ceilDiv(affected * options.percentage(), BurnInOptions.ALL);
  }
}

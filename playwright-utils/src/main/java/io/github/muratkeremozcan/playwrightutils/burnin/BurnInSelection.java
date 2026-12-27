package io.github.muratkeremozcan.playwrightutils.burnin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The outcome of an analysis.
 *
 * @param tests the test classes to repeat, after sampling; changed ones come first
 * @param affectedTests every affected test class, before sampling, in the same order
 * @param changedFiles every changed file, relative to the project root
 * @param skippedFiles the changed files that a skip pattern matched
 * @param dependenciesRead false when class dependencies could not be read, so that only changed
 *     test classes count as affected
 */
public record BurnInSelection(
    List<AffectedTest> tests,
    List<AffectedTest> affectedTests,
    List<String> changedFiles,
    List<String> skippedFiles,
    boolean dependenciesRead) {

  /** Copies the lists. */
  public BurnInSelection {
    tests = List.copyOf(tests);
    affectedTests = List.copyOf(affectedTests);
    changedFiles = List.copyOf(changedFiles);
    skippedFiles = List.copyOf(skippedFiles);
  }

  /** Returns the class names of {@link #tests()} by module name. Only modules with tests appear. */
  public Map<String, List<String>> classNamesByModule() {
    var byModule = new TreeMap<String, List<String>>();
    for (var test : tests) {
      byModule.computeIfAbsent(test.module(), module -> new ArrayList<>()).add(test.className());
    }
    byModule.replaceAll((module, classNames) -> List.copyOf(classNames));
    return Collections.unmodifiableMap(byModule);
  }
}

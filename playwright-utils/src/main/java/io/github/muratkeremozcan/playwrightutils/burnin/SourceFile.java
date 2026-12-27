package io.github.muratkeremozcan.playwrightutils.burnin;

import java.util.Comparator;

/**
 * A Java source file. Git reports changes by file, so a file with all its classes is the unit of
 * the analysis.
 *
 * @param module the module name
 * @param path the path below its source folder, such as {@code com/acme/Movie.java}
 */
record SourceFile(String module, String path) implements Comparable<SourceFile> {

  static final String EXTENSION = ".java";

  private static final Comparator<SourceFile> ORDER =
      Comparator.comparing(SourceFile::module).thenComparing(SourceFile::path);

  /** Returns the name of the class that carries the file's name, with slashes. */
  String className() {
    return path.substring(0, path.length() - EXTENSION.length());
  }

  String packageName() {
    return path.substring(0, Math.max(0, path.lastIndexOf('/'))).replace('/', '.');
  }

  /** Returns whether the file declares a package or a module, which need not compile to a class. */
  boolean isDescriptor() {
    return path.endsWith("package-info.java") || path.endsWith("module-info.java");
  }

  @Override
  public int compareTo(SourceFile other) {
    return ORDER.compare(this, other);
  }
}

package io.github.muratkeremozcan.playwrightutils.log;

/**
 * The test that entries belong to.
 *
 * @param id unique within the run
 * @param className the binary name of the test class
 * @param name the method name, followed by the display name of the invocation if there are several
 * @param worker the worker that runs the test
 */
record LoggedTest(String id, String className, String name, int worker) {

  /** Returns the class name with nested classes written as in source code. */
  String qualifiedClassName() {
    return className.replace('$', '.');
  }

  /** Returns the class and test name without the package. */
  String label() {
    var simpleName = className.substring(className.lastIndexOf('.') + 1);
    return simpleName.replace('$', '.') + "." + name;
  }
}

package io.github.muratkeremozcan.playwrightutils.schema;

/** Builds the paths that validation errors report. */
final class JsonPaths {

  static final String BODY = "";

  private JsonPaths() {}

  static String child(String parent, String field) {
    return parent + "/" + field.replace("~", "~0").replace("/", "~1");
  }

  /** The JSON Pointer to the whole body is an empty string, which reads as a gap in a message. */
  static String display(String path) {
    return path.isEmpty() ? "root" : path;
  }
}

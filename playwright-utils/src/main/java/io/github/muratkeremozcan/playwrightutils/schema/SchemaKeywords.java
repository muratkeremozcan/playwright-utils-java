package io.github.muratkeremozcan.playwrightutils.schema;

import java.util.Set;

/** What a walk through an OpenAPI document has to know about the fields it meets. */
final class SchemaKeywords {

  private static final Set<String> DATA = Set.of("example", "examples", "enum", "const", "default");

  /** The last two hold named objects of the document itself. */
  private static final Set<String> NAME_MAPS =
      Set.of(
          "properties",
          "patternProperties",
          "definitions",
          "$defs",
          "dependentSchemas",
          "dependentRequired",
          "schemas",
          "responses");

  private SchemaKeywords() {}

  /** Returns true when the value is data, so nothing inside it is a reference. */
  static boolean holdsData(String keyword) {
    return DATA.contains(keyword);
  }

  /** Returns true when the keys of the value are names that the author chose. */
  static boolean holdsNamedSchemas(String keyword) {
    return NAME_MAPS.contains(keyword);
  }
}

package io.github.muratkeremozcan.playwrightutils.api;

import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.databind.JsonNode;

/** Flattens a nested query object into parameters in bracket notation. */
final class QueryParameters {

  private QueryParameters() {}

  static Map<String, String> of(Object query) {
    var parameters = new LinkedHashMap<String, String>();
    if (query != null) {
      var tree = JsonBodies.toTree(query);
      if (!tree.isObject()) {
        throw new IllegalArgumentException(
            "A query needs named fields, as a record or a map has, but was "
                + query.getClass().getName());
      }
      tree.properties().forEach(field -> add(parameters, field.getKey(), field.getValue()));
    }
    return parameters;
  }

  private static void add(Map<String, String> parameters, String name, JsonNode value) {
    if (value.isObject()) {
      value
          .properties()
          .forEach(field -> add(parameters, nested(name, field.getKey()), field.getValue()));
    } else if (value.isArray()) {
      // A null item is left out and the items after it keep their index.
      for (var index = 0; index < value.size(); index++) {
        add(parameters, nested(name, index), value.get(index));
      }
    } else if (!value.isNull()) {
      parameters.put(name, value.asString());
    }
  }

  private static String nested(String name, Object key) {
    return name + "[" + key + "]";
  }
}

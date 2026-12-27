package io.github.muratkeremozcan.playwrightutils.files;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/** Turns header cells into map keys. */
final class Columns {

  private Columns() {}

  /** Names blank headers {@code ColumnN} and adds {@code _1}, {@code _2} to repeated ones. */
  static List<String> named(List<String> headers) {
    var used = new HashSet<String>();
    var names = new ArrayList<String>(headers.size());
    for (var index = 0; index < headers.size(); index++) {
      var header = headers.get(index);
      var base = header == null || header.isBlank() ? "Column" + (index + 1) : header;
      var name = base;
      for (var suffix = 1; !used.add(name); suffix++) {
        name = base + "_" + suffix;
      }
      names.add(name);
    }
    return Collections.unmodifiableList(names);
  }

  /** Names columns {@code 1}, {@code 2} and so on. */
  static List<String> numbered(int count) {
    return IntStream.rangeClosed(1, count).mapToObj(String::valueOf).toList();
  }

  /** Pairs names with values in column order. Values may be null, which {@code Map.of} rejects. */
  static <V> Map<String, V> row(List<String> names, List<V> values) {
    var row = LinkedHashMap.<String, V>newLinkedHashMap(names.size());
    for (var index = 0; index < names.size(); index++) {
      row.put(names.get(index), values.get(index));
    }
    return Collections.unmodifiableMap(row);
  }
}

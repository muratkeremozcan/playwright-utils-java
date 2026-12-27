package io.github.muratkeremozcan.playwrightutils.files;

import java.util.List;
import java.util.Map;

/**
 * One sheet of an Excel file.
 *
 * @param name the name on the sheet's tab
 * @param rows one map per row from column name to value. A value is a {@code String}, {@code
 *     Double}, {@code Boolean} or {@code java.time.LocalDateTime}, or null for an empty cell
 */
public record XlsxSheet(String name, List<Map<String, Object>> rows) {}

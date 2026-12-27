package io.github.muratkeremozcan.playwrightutils.files;

import java.util.List;
import java.util.Map;

/**
 * The content of a CSV file.
 *
 * @param file where the content came from
 * @param headers the column names in order, empty when headers are not parsed
 * @param rows one map per row from column name to text; an empty field is null
 */
public record CsvFile(FileDetails file, List<String> headers, List<Map<String, String>> rows) {}

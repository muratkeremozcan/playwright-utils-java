package io.github.muratkeremozcan.playwrightutils.files;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

/** The only class that touches Commons CSV. */
final class CsvParsing {

  private static final String BYTE_ORDER_MARK = "\uFEFF";

  private CsvParsing() {}

  static CsvFile parse(FileDetails file, String content, CsvOptions options) throws IOException {
    var text = content.startsWith(BYTE_ORDER_MARK) ? content.substring(1) : content;
    var format =
        CSVFormat.DEFAULT
            .builder()
            .setDelimiter(options.delimiter().orElseGet(() -> DelimiterDetector.detect(text)))
            .setIgnoreEmptyLines(true)
            .setIgnoreSurroundingSpaces(options.trim())
            .setTrim(options.trim())
            .get();
    try (var parser = CSVParser.parse(text, format)) {
      return toFile(file, parser.getRecords(), options.parseHeaders());
    }
  }

  private static CsvFile toFile(FileDetails file, List<CSVRecord> records, boolean parseHeaders) {
    if (!parseHeaders) {
      var rows =
          records.stream()
              .map(cells -> Columns.row(Columns.numbered(cells.size()), values(cells)))
              .toList();
      return new CsvFile(file, List.of(), rows);
    }
    if (records.isEmpty()) {
      return new CsvFile(file, List.of(), List.of());
    }
    var headers = Columns.named(records.getFirst().toList());
    return new CsvFile(file, headers, rows(file, headers, records.subList(1, records.size())));
  }

  private static List<Map<String, String>> rows(
      FileDetails file, List<String> headers, List<CSVRecord> records) {
    var rows = new ArrayList<Map<String, String>>();
    for (var cells : records) {
      if (cells.size() != headers.size()) {
        throw new CsvException(
            file.path(),
            "row %d has %d values for %d headers"
                .formatted(rows.size() + 1, cells.size(), headers.size()),
            null);
      }
      rows.add(Columns.row(headers, values(cells)));
    }
    return List.copyOf(rows);
  }

  private static List<String> values(CSVRecord cells) {
    return cells.stream().map(value -> value.isEmpty() ? null : value).toList();
  }
}

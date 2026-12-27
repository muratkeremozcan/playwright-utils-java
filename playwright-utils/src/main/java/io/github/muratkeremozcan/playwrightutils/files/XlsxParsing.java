package io.github.muratkeremozcan.playwrightutils.files;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** The only class that touches Apache POI. */
final class XlsxParsing {

  private XlsxParsing() {}

  static XlsxFile parse(FileSource source, XlsxOptions options) throws IOException {
    try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(source.bytes()))) {
      var sheets =
          StreamSupport.stream(workbook.spliterator(), false)
              .map(sheet -> new XlsxSheet(sheet.getSheetName(), rows(sheet, options)))
              .toList();
      return new XlsxFile(source.file(), sheets, activeSheet(sheets, options));
    }
  }

  private static XlsxSheet activeSheet(List<XlsxSheet> sheets, XlsxOptions options) {
    return sheets.stream()
        .filter(sheet -> options.sheetName().filter(sheet.name()::equals).isPresent())
        .findFirst()
        .or(() -> sheets.stream().findFirst())
        .orElseGet(() -> new XlsxSheet("", List.of()));
  }

  private static List<Map<String, Object>> rows(Sheet sheet, XlsxOptions options) {
    var rows = new ArrayList<Map<String, Object>>();
    var headers = options.parseHeaders() ? headers(sheet.getRow(0)) : List.<String>of();
    for (var index = options.parseHeaders() ? 1 : 0; index <= sheet.getLastRowNum(); index++) {
      var row = sheet.getRow(index);
      var names = options.parseHeaders() ? headers : Columns.numbered(width(row));
      rows.add(Columns.row(names, values(row, names.size())));
    }
    return List.copyOf(rows);
  }

  private static List<String> headers(Row row) {
    // Headers are names, so take the text that Excel shows, such as 2024 for a number cell.
    var formatter = new DataFormatter();
    formatter.setUseCachedValuesForFormulaCells(true);
    return Columns.named(
        IntStream.range(0, width(row))
            .mapToObj(column -> formatter.formatCellValue(row.getCell(column)))
            .toList());
  }

  private static int width(Row row) {
    return row == null ? 0 : Math.max(row.getLastCellNum(), 0);
  }

  private static List<Object> values(Row row, int width) {
    var values = new ArrayList<Object>(width);
    for (var column = 0; column < width; column++) {
      var cell = row == null ? null : row.getCell(column);
      values.add(cell == null ? null : value(cell));
    }
    return values;
  }

  private static Object value(Cell cell) {
    var type =
        cell.getCellType() == CellType.FORMULA
            ? cell.getCachedFormulaResultType()
            : cell.getCellType();
    return switch (type) {
      case STRING -> cell.getStringCellValue();
      case BOOLEAN -> cell.getBooleanCellValue();
      case NUMERIC -> number(cell);
      case ERROR -> FormulaError.forInt(cell.getErrorCellValue()).getString();
      default -> null;
    };
  }

  private static Object number(Cell cell) {
    if (DateUtil.isCellDateFormatted(cell)) {
      return cell.getLocalDateTimeCellValue();
    }
    return cell.getNumericCellValue();
  }
}

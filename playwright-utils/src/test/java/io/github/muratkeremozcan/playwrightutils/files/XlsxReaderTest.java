package io.github.muratkeremozcan.playwrightutils.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Map;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class XlsxReaderTest {

  private static final String SAMPLE = "transactions_export.xlsx";

  @TempDir Path folder;

  @Test
  void readsTypedCellsOfTheSampleFile() {
    var path = Samples.path(SAMPLE);

    var xlsx = XlsxReader.read(path);

    assertThat(xlsx.file()).isEqualTo(new FileDetails(path.toString(), SAMPLE, "xlsx"));
    assertThat(xlsx.sheets()).extracting(XlsxSheet::name).containsExactly("Transaction");
    var rows = xlsx.sheets().getFirst().rows();
    assertThat(rows).hasSize(5665);
    assertThat(rows.getFirst())
        .hasSize(595)
        .contains(
            entry("id", 2_024_636.0),
            entry("transaction_id", "845e5c3ccbeb"),
            entry("date", LocalDateTime.parse("2025-06-18T10:14:44.843")),
            entry("fraud_score", 0.9),
            entry("blackbox_score", null),
            entry("state", "APPROVE"));
    assertThat(rows.get(3))
        .contains(entry("transaction_id", "9d6110207aca"), entry("fraud_score", 0.9));
    assertThat(rows.getLast())
        .contains(entry("id", 2_018_972.0), entry("transaction_id", "b9104dbc7ae5"));
    assertThat(rows)
        .anySatisfy(row -> assertThat(row.get("cvv_result")).isInstanceOf(Boolean.class));
  }

  @Test
  void readsEverySheetFromPathAndBytes() throws IOException {
    var bytes = workbook();
    var path = Files.write(folder.resolve("report.xlsx"), bytes);

    var fromPath = XlsxReader.read(path);
    var fromBytes = XlsxReader.read(bytes);

    assertThat(fromPath.sheets()).extracting(XlsxSheet::name).containsExactly("Users", "Totals");
    assertThat(fromBytes.sheets()).isEqualTo(fromPath.sheets());
    assertThat(fromBytes.file().path()).isEqualTo("<bytes>");
    assertThat(fromPath.activeSheet().name()).isEqualTo("Users");
  }

  @Test
  void convertsFormulasErrorsAndGaps() throws IOException {
    var options = XlsxOptions.builder().sheetName("Totals").build();

    var rows = XlsxReader.read(workbook(), options).activeSheet().rows();

    assertThat(rows).hasSize(3);
    assertThat(rows.getFirst())
        .containsExactly(entry("2024", 3.0), entry("Column2", true), entry("sum", "#DIV/0!"));
    assertThat(rows.get(1))
        .containsExactly(entry("2024", null), entry("Column2", null), entry("sum", null));
    assertThat(rows.get(2)).containsEntry("sum", "last");
  }

  @Test
  void makesTheNamedSheetActive() throws IOException {
    var options = XlsxOptions.builder().sheetName("Totals").build();

    assertThat(XlsxReader.read(workbook(), options).activeSheet().name()).isEqualTo("Totals");
  }

  @Test
  void fallsBackToTheFirstSheetForAnUnknownName() throws IOException {
    var options = XlsxOptions.builder().sheetName("Nope").build();

    var xlsx = XlsxReader.read(workbook(), options);

    assertThat(xlsx.activeSheet()).isEqualTo(xlsx.sheets().getFirst());
    assertThat(xlsx.activeSheet().name()).isEqualTo("Users");
  }

  @Test
  void numbersTheColumnsWithoutHeaders() throws IOException {
    var options = XlsxOptions.builder().parseHeaders(false).build();

    assertThat(XlsxReader.read(workbook(), options).activeSheet().rows())
        .containsExactly(Map.of("1", "name", "2", "name"), Map.of("1", "Ann", "2", "Lee"));
  }

  @Test
  void renamesRepeatedHeaders() throws IOException {
    assertThat(XlsxReader.read(workbook()).activeSheet().rows())
        .containsExactly(Map.of("name", "Ann", "name_1", "Lee"));
  }

  @Test
  void namesTheMissingFile() {
    var path = folder.resolve("missing.xlsx");

    assertThatThrownBy(() -> XlsxReader.read(path))
        .isInstanceOf(XlsxException.class)
        .hasMessageContaining(path.toString())
        .hasMessageContaining("does not exist");
  }

  @Test
  void namesTheCorruptFile() throws IOException {
    var text = Files.writeString(folder.resolve("text.xlsx"), "not a workbook");
    var whole = Samples.bytes(SAMPLE);
    var truncated =
        Files.write(folder.resolve("half.xlsx"), Arrays.copyOf(whole, whole.length / 2));
    var otherZip = Samples.path("cases_export.zip");

    for (var path : new Path[] {text, truncated, otherZip}) {
      assertThatThrownBy(() -> XlsxReader.read(path))
          .isInstanceOf(XlsxException.class)
          .hasMessageContaining(path.toString());
    }
  }

  private static byte[] workbook() throws IOException {
    try (var workbook = new XSSFWorkbook();
        var output = new ByteArrayOutputStream()) {
      var users = workbook.createSheet("Users");
      var header = users.createRow(0);
      header.createCell(0).setCellValue("name");
      header.createCell(1).setCellValue("name");
      var user = users.createRow(1);
      user.createCell(0).setCellValue("Ann");
      user.createCell(1).setCellValue("Lee");

      var totals = workbook.createSheet("Totals");
      var totalsHeader = totals.createRow(0);
      totalsHeader.createCell(0).setCellValue(2024);
      totalsHeader.createCell(2).setCellValue("sum");
      var first = totals.createRow(1);
      first.createCell(0).setCellFormula("1+2");
      workbook.getCreationHelper().createFormulaEvaluator().evaluateFormulaCell(first.getCell(0));
      first.createCell(1).setCellValue(true);
      first.createCell(2).setCellErrorValue(FormulaError.DIV0.getCode());
      totals.createRow(3).createCell(2).setCellValue("last");
      workbook.write(output);
      return output.toByteArray();
    }
  }
}

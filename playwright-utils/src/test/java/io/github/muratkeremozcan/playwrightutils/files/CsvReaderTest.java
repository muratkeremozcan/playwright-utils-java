package io.github.muratkeremozcan.playwrightutils.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CsvReaderTest {

  private static final String SAMPLE = "export_alerts.csv";

  @TempDir Path folder;

  @Test
  void readsHeadersAndRowsOfTheSampleFile() {
    var csv = CsvReader.read(Samples.path(SAMPLE));

    assertThat(csv.headers())
        .containsExactly(
            "alert_id",
            "alert_trigger_name",
            "trigger_deleted_at",
            "alert_created_at",
            "alert_deadline_time",
            "alert_status",
            "alert_assignee",
            "transaction_id",
            "transaction_amount");
    assertThat(csv.rows()).hasSize(184);
    assertThat(csv.rows().getFirst())
        .containsExactly(
            entry("alert_id", "osTScDozHCmc5dBQq5JLDz"),
            entry("alert_trigger_name", "default_test_trigger_01"),
            entry("trigger_deleted_at", null),
            entry("alert_created_at", "2025-03-10T14:29:42.480Z"),
            entry("alert_deadline_time", null),
            entry("alert_status", "open"),
            entry("alert_assignee", null),
            entry("transaction_id", "50cc9ed69172"),
            entry("transaction_amount", "106.37 USD"));
    assertThat(csv.rows().get(1)).containsEntry("transaction_amount", "106.37 USD");
    assertThat(csv.rows().getLast()).containsEntry("alert_id", "2WkX7488Ap8Wh1j9ZKHceP");
  }

  @Test
  void readsTheSameRowsFromPathBytesAndText() {
    var bytes = Samples.bytes(SAMPLE);

    var fromPath = CsvReader.read(Samples.path(SAMPLE));
    var fromBytes = CsvReader.read(bytes);
    var fromText = CsvReader.readContent(new String(bytes, StandardCharsets.UTF_8));

    assertThat(fromPath.rows()).hasSize(184).isEqualTo(fromBytes.rows()).isEqualTo(fromText.rows());
    assertThat(fromPath.file())
        .isEqualTo(new FileDetails(Samples.path(SAMPLE).toString(), SAMPLE, "csv"));
    assertThat(fromBytes.file()).isEqualTo(new FileDetails("<bytes>", "<bytes>", "csv"));
    assertThat(fromText.file()).isEqualTo(new FileDetails("<content>", "<content>", "csv"));
  }

  @Test
  void keepsValuesAsText() {
    var csv = CsvReader.readContent("name,age\nJohn,30\nJane,25");

    assertThat(csv.headers()).containsExactly("name", "age");
    assertThat(csv.rows())
        .containsExactly(Map.of("name", "John", "age", "30"), Map.of("name", "Jane", "age", "25"));
  }

  @ParameterizedTest
  @ValueSource(strings = {",", ";", "\t", "|"})
  void detectsTheDelimiter(String delimiter) {
    var content = "id_name_note\n1_Ann_x\n2_Bob_\n".replace("_", delimiter);

    var csv = CsvReader.readContent(content);

    assertThat(csv.headers()).containsExactly("id", "name", "note");
    assertThat(csv.rows().getFirst()).isEqualTo(Map.of("id", "1", "name", "Ann", "note", "x"));
    assertThat(csv.rows().getLast()).containsEntry("name", "Bob").containsEntry("note", null);
  }

  @Test
  void ignoresDelimitersInsideQuotesWhenDetecting() {
    var csv = CsvReader.readContent("name;note\nAnn;\"a,b,c\nd,e,f\"\nO'Neil;x\n");

    assertThat(csv.headers()).containsExactly("name", "note");
    assertThat(csv.rows())
        .containsExactly(
            Map.of("name", "Ann", "note", "a,b,c\nd,e,f"), Map.of("name", "O'Neil", "note", "x"));
  }

  @Test
  void usesTheGivenDelimiterWithoutDetection() {
    var options = CsvOptions.builder().delimiter(";").build();

    var csv = CsvReader.readContent("a,b;c\n1,2;3", options);

    assertThat(csv.headers()).containsExactly("a,b", "c");
    assertThat(csv.rows()).containsExactly(Map.of("a,b", "1,2", "c", "3"));
  }

  @Test
  void rejectsAnEmptyDelimiter() {
    var builder = CsvOptions.builder();

    assertThatIllegalArgumentException().isThrownBy(() -> builder.delimiter(""));
  }

  @Test
  void decodesWithTheGivenEncoding() throws IOException {
    var latin1 = StandardCharsets.ISO_8859_1;
    var path = Files.write(folder.resolve("latin1.csv"), "city\nMálaga".getBytes(latin1));
    var options = CsvOptions.builder().encoding(latin1).build();

    assertThat(CsvReader.read(path, options).rows()).containsExactly(Map.of("city", "Málaga"));
    assertThatThrownBy(() -> CsvReader.read(path))
        .isInstanceOf(CsvException.class)
        .hasMessageContaining(path.toString())
        .hasMessageContaining("not valid UTF-8");
  }

  @Test
  void dropsTheByteOrderMark() {
    assertThat(CsvReader.readContent("\uFEFFid,name\n1,Ann").headers())
        .containsExactly("id", "name");
  }

  @Test
  void numbersTheColumnsWithoutHeaders() {
    var options = CsvOptions.builder().parseHeaders(false).build();

    var csv = CsvReader.readContent("a,b\n1,2", options);

    assertThat(csv.headers()).isEmpty();
    assertThat(csv.rows()).containsExactly(Map.of("1", "a", "2", "b"), Map.of("1", "1", "2", "2"));
  }

  @Test
  void trimsUnlessToldOtherwise() {
    var content = " id , name \n 1 , \"Ann, Bob\" \n";
    var untrimmed = CsvOptions.builder().trim(false).build();

    assertThat(CsvReader.readContent(content).rows())
        .containsExactly(Map.of("id", "1", "name", "Ann, Bob"));
    assertThat(CsvReader.readContent(" id , name \n 1 , Ann \n", untrimmed).rows())
        .containsExactly(Map.of(" id ", " 1 ", " name ", " Ann "));
  }

  @Test
  void renamesRepeatedAndBlankHeaders() {
    assertThat(CsvReader.readContent("id,id,,id\n1,2,3,4").rows())
        .containsExactly(Map.of("id", "1", "id_1", "2", "Column3", "3", "id_2", "4"));
  }

  @Test
  void readsAnEmptyFileAsNoRows() {
    var csv = CsvReader.read(new byte[0]);

    assertThat(csv.headers()).isEmpty();
    assertThat(csv.rows()).isEmpty();
  }

  @Test
  void namesTheMissingFile() {
    var path = folder.resolve("missing.csv");

    assertThatThrownBy(() -> CsvReader.read(path))
        .isInstanceOfSatisfying(
            CsvException.class, e -> assertThat(e.path()).isEqualTo(path.toString()))
        .hasMessageContaining(path.toString())
        .hasMessageContaining("does not exist")
        .hasCauseInstanceOf(NoSuchFileException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"id,name\n1,\"never closed", "id,name\n1,Ann\n2", "id,name\n1,Ann,x"})
  void namesTheCorruptFile(String content) throws IOException {
    var path = Files.writeString(folder.resolve("corrupt.csv"), content);

    assertThatThrownBy(() -> CsvReader.read(path))
        .isInstanceOf(CsvException.class)
        .hasMessageContaining(path.toString());
  }

  @Test
  void namesTheRowThatDoesNotFitTheHeaders() {
    assertThatThrownBy(() -> CsvReader.readContent("id,name\n1,Ann\n2"))
        .hasMessage("Cannot read CSV file <content>: row 2 has 1 values for 2 headers");
  }
}

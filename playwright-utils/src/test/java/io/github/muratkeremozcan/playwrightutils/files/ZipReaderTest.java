package io.github.muratkeremozcan.playwrightutils.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ZipReaderTest {

  private static final String SAMPLE = "cases_export.zip";
  private static final String FOLDER = "Case_53125_10-19-22_AM/";
  private static final String CASE_DATA = FOLDER + "Case_53125_10-19-22_AM_case_data.csv";

  @TempDir Path folder;

  @Test
  void listsTheEntriesOfTheSampleFile() {
    var path = Samples.path(SAMPLE);

    var zip = ZipReader.read(path);

    assertThat(zip.file()).isEqualTo(new FileDetails(path.toString(), SAMPLE, "zip"));
    assertThat(zip.entries())
        .hasSize(1616)
        .startsWith(FOLDER, CASE_DATA)
        .endsWith("Case_82124_4-28-36_PM/Case_82124_4-28-36_PM_audit_log.csv");
    assertThat(ZipReader.read(Samples.bytes(SAMPLE)).entries()).isEqualTo(zip.entries());
  }

  @Test
  void extractsAnEntryThatTheCsvReaderAccepts() {
    var bytes = ZipReader.extract(Samples.path(SAMPLE), CASE_DATA);

    assertThat(bytes).hasSize(382);
    assertThat(ZipReader.extract(Samples.bytes(SAMPLE), CASE_DATA)).isEqualTo(bytes);
    var csv = CsvReader.read(bytes);
    assertThat(csv.headers())
        .containsExactly(
            "case_id",
            "case_title",
            "alert_trigger_name",
            "transaction_ids",
            "user_fullname",
            "case_updated_at",
            "case_priority",
            "case_progress",
            "transaction_amount",
            "case_status",
            "case_created_at");
    assertThat(csv.rows().getFirst())
        .containsEntry("case_priority", "high")
        .containsEntry("transaction_ids", "3b38a7b666e7, 927f4d53fd48");
  }

  @Test
  void namesTheMissingEntry() {
    var path = Samples.path(SAMPLE);
    var folderWithoutSlash = FOLDER.substring(0, FOLDER.length() - 1);

    for (var name : List.of("nope.csv", folderWithoutSlash)) {
      assertThatThrownBy(() -> ZipReader.extract(path, name))
          .isInstanceOf(ZipException.class)
          .hasMessageContaining(path.toString())
          .hasMessageEndingWith("it has no entry named " + name);
    }
  }

  @Test
  void namesTheMissingFile() {
    var path = folder.resolve("missing.zip");

    assertThatThrownBy(() -> ZipReader.read(path))
        .isInstanceOf(ZipException.class)
        .hasMessageContaining(path.toString())
        .hasMessageContaining("does not exist");
  }

  @Test
  void namesTheCorruptFile() throws IOException {
    var whole = Samples.bytes(SAMPLE);
    var text = Files.writeString(folder.resolve("text.zip"), "not an archive");
    var truncated = Files.write(folder.resolve("half.zip"), Arrays.copyOf(whole, whole.length / 2));

    for (var path : List.of(text, truncated)) {
      assertThatThrownBy(() -> ZipReader.read(path))
          .isInstanceOf(ZipException.class)
          .hasMessageContaining(path.toString());
    }
  }

  @Test
  void namesTheEntryWhoseContentIsDamaged() throws IOException {
    var archive = storedArchive("report.csv", "id,total");
    // Stored entries hold their content as is, so this changes data and leaves the index intact.
    archive[new String(archive, StandardCharsets.ISO_8859_1).indexOf("id,total")] = 'x';

    assertThatThrownBy(() -> ZipReader.extract(archive, "report.csv"))
        .isInstanceOf(ZipException.class)
        .hasMessageContaining("report.csv is damaged");
  }

  private static byte[] storedArchive(String name, String content) throws IOException {
    var bytes = content.getBytes(StandardCharsets.UTF_8);
    var checksum = new CRC32();
    checksum.update(bytes);
    var entry = new ZipEntry(name);
    entry.setMethod(ZipEntry.STORED);
    entry.setSize(bytes.length);
    entry.setCrc(checksum.getValue());
    var archive = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(archive)) {
      zip.putNextEntry(entry);
      zip.write(bytes);
    }
    return archive.toByteArray();
  }

  @Test
  void reportsCorruptBytesWithoutNamingTheTemporaryFile() {
    assertThatThrownBy(() -> ZipReader.read(new byte[] {1, 2, 3}))
        .isInstanceOf(ZipException.class)
        .hasMessageStartingWith("Cannot read ZIP file <bytes>: ")
        .hasMessageNotContaining("playwright-utils-");
  }
}

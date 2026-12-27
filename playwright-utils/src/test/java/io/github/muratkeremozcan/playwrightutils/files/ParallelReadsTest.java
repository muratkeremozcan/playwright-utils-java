package io.github.muratkeremozcan.playwrightutils.files;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

class ParallelReadsTest {

  @Test
  void returnsTheSameContentToEveryThread() throws Exception {
    Callable<List<Object>> readAll =
        () ->
            List.of(
                CsvReader.read(Samples.path("export_alerts.csv")),
                PdfReader.read(Samples.path("simple.pdf")),
                ZipReader.read(Samples.bytes("cases_export.zip")));
    var expected = readAll.call();

    try (var threads = Executors.newFixedThreadPool(8)) {
      for (var result : threads.invokeAll(Collections.nCopies(32, readAll))) {
        assertThat(result.get()).isEqualTo(expected);
      }
    }
  }
}

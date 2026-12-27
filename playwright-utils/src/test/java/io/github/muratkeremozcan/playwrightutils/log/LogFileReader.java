package io.github.muratkeremozcan.playwrightutils.log;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Reads log files back. */
final class LogFileReader {

  private static final int HEADER_LINES = 4;

  private LogFileReader() {}

  static List<Path> files(Path root) throws IOException {
    try (var paths = Files.walk(root)) {
      return paths.filter(path -> path.toString().endsWith(".log")).sorted().toList();
    }
  }

  /** Returns the lines below the header. */
  static List<String> entries(Path file) throws IOException {
    return Files.readAllLines(file).stream().skip(HEADER_LINES).toList();
  }
}

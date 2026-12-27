package io.github.muratkeremozcan.playwrightutils.files;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The files that the sample backend serves for download. Gradle runs tests in the module folder.
 */
final class Samples {

  static final Path FOLDER = Path.of("../sample-app/backend/src/main/resources/static/files");

  private Samples() {}

  static Path path(String name) {
    return FOLDER.resolve(name);
  }

  static byte[] bytes(String name) {
    try {
      return Files.readAllBytes(path(name));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}

package io.github.muratkeremozcan.playwrightutils.files;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Reads ZIP files. Needs no extra library, and never writes an entry to disk. */
public final class ZipReader {

  private static final String EXTENSION = "zip";

  private ZipReader() {}

  /** Lists the entries of a file. */
  public static ZipArchive read(Path path) {
    var file = FileSource.details(path, EXTENSION);
    return open(path, file, zip -> list(file, zip));
  }

  /** Lists the entries of an archive held in memory, such as a response body. */
  public static ZipArchive read(byte[] bytes) {
    var source = FileSource.of(bytes, EXTENSION);
    return open(source, zip -> list(source.file(), zip));
  }

  /**
   * Returns the bytes of one entry of a file.
   *
   * @param entry the full name, as {@link ZipArchive#entries()} lists it
   */
  public static byte[] extract(Path path, String entry) {
    Objects.requireNonNull(entry, "entry");
    var file = FileSource.details(path, EXTENSION);
    return open(path, file, zip -> bytesOf(entry, file, zip));
  }

  /**
   * Returns the bytes of one entry of an archive held in memory.
   *
   * @param entry the full name, as {@link ZipArchive#entries()} lists it
   */
  public static byte[] extract(byte[] bytes, String entry) {
    Objects.requireNonNull(entry, "entry");
    var source = FileSource.of(bytes, EXTENSION);
    return open(source, zip -> bytesOf(entry, source.file(), zip));
  }

  private static ZipArchive list(FileDetails file, ZipFile zip) {
    return new ZipArchive(file, zip.stream().map(ZipEntry::getName).toList());
  }

  private static byte[] bytesOf(String name, FileDetails file, ZipFile zip) throws IOException {
    var entry = zip.getEntry(name);
    // ZipFile also finds the folder "a/" when asked for "a".
    if (entry == null || !entry.getName().equals(name)) {
      throw new ZipException(file.path(), "it has no entry named " + name, null);
    }
    try (var content = zip.getInputStream(entry)) {
      var bytes = content.readAllBytes();
      // ZipFile leaves the comparison with the stored checksum to its caller.
      var checksum = new CRC32();
      checksum.update(bytes);
      if (checksum.getValue() != entry.getCrc()) {
        throw new ZipException(file.path(), "the entry " + name + " is damaged", null);
      }
      return bytes;
    }
  }

  private static <T> T open(Path path, FileDetails file, Action<T> action) {
    return FileSource.attempt(
        file,
        ZipException::new,
        () -> {
          try (var zip = new ZipFile(path.toFile())) {
            return action.apply(zip);
          }
        });
  }

  /**
   * Opens bytes through a temporary file. Only ZipFile reads the archive's own index, which is what
   * reveals a truncated download; ZipInputStream would return the entries it happened to reach.
   */
  private static <T> T open(FileSource source, Action<T> action) {
    return FileSource.attempt(
        source.file(),
        ZipException::new,
        () -> {
          var copy = Files.createTempFile("playwright-utils-", ".zip");
          try {
            Files.write(copy, source.bytes());
            return open(copy, source.file(), action);
          } finally {
            Files.delete(copy);
          }
        });
  }

  /** Something to do with an open archive. */
  @FunctionalInterface
  private interface Action<T> {
    T apply(ZipFile zip) throws IOException;
  }
}

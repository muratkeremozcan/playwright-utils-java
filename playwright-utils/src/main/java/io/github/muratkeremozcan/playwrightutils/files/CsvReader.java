package io.github.muratkeremozcan.playwrightutils.files;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.file.Path;
import java.util.Objects;

/** Reads CSV files. Needs {@code org.apache.commons:commons-csv} on the classpath. */
public final class CsvReader {

  private static final String EXTENSION = "csv";
  private static final String LIBRARY = "org.apache.commons:commons-csv";

  private CsvReader() {}

  /** Reads a file with the default options. */
  public static CsvFile read(Path path) {
    return read(path, CsvOptions.builder().build());
  }

  /** Reads a file. */
  public static CsvFile read(Path path, CsvOptions options) {
    return decode(FileSource.of(path, EXTENSION, CsvException::new), options);
  }

  /** Reads bytes, such as a response body or a ZIP entry, with the default options. */
  public static CsvFile read(byte[] bytes) {
    return read(bytes, CsvOptions.builder().build());
  }

  /** Reads bytes, such as a response body or a ZIP entry. */
  public static CsvFile read(byte[] bytes, CsvOptions options) {
    return decode(FileSource.of(bytes, EXTENSION), options);
  }

  /** Reads CSV text with the default options. */
  public static CsvFile readContent(String content) {
    return readContent(content, CsvOptions.builder().build());
  }

  /** Reads CSV text. The encoding option has no effect, because the text is already decoded. */
  public static CsvFile readContent(String content, CsvOptions options) {
    Objects.requireNonNull(content, "content");
    return parse(
        new FileDetails(FileSource.CONTENT, FileSource.CONTENT, EXTENSION), content, options);
  }

  private static CsvFile decode(FileSource source, CsvOptions options) {
    return parse(source.file(), decode(source, options.encoding()), options);
  }

  private static String decode(FileSource source, Charset encoding) {
    try {
      // Unlike new String(...), a decoder reports bytes that do not fit the encoding.
      return encoding.newDecoder().decode(ByteBuffer.wrap(source.bytes())).toString();
    } catch (CharacterCodingException e) {
      throw new CsvException(source.file().path(), "the content is not valid " + encoding, e);
    }
  }

  private static CsvFile parse(FileDetails file, String content, CsvOptions options) {
    return FileSource.attemptWith(
        LIBRARY, file, CsvException::new, () -> CsvParsing.parse(file, content, options));
  }
}

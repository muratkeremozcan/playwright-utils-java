package io.github.muratkeremozcan.playwrightutils.files;

import java.util.Map;
import java.util.Optional;

/**
 * The content of a PDF file.
 *
 * @param file where the content came from
 * @param text the extracted text, empty when the PDF has none
 * @param pageCount the number of pages in the file, whatever the page limit was
 * @param metadata the document information, such as {@code Title}, {@code Author} and {@code
 *     Producer}, as written in the file
 * @param vectorBased whether the pages that were read hold no extractable text
 * @param extractionNotes why there is no text, or empty when there is
 */
public record PdfFile(
    FileDetails file,
    String text,
    int pageCount,
    Map<String, String> metadata,
    boolean vectorBased,
    Optional<String> extractionNotes) {}

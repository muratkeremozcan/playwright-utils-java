package io.github.muratkeremozcan.playwrightutils.files;

import java.io.IOException;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

/** The only class that touches PDFBox. */
final class PdfParsing {

  private static final String NO_TEXT =
      "The pages that were read have no extractable text, so they appear to be vector-based. "
          + "Text extraction from vector-based PDFs is not supported. "
          + "Consider using a different PDF generation method that embeds text.";

  private PdfParsing() {}

  static PdfFile parse(FileSource source, PdfOptions options) throws IOException {
    try (var document = Loader.loadPDF(source.bytes())) {
      if (document.getNumberOfPages() == 0) {
        throw new PdfException(source.file().path(), "the file has no pages", null);
      }
      var text = text(document, options);
      var vectorBased = text.isEmpty();
      return new PdfFile(
          source.file(),
          text,
          document.getNumberOfPages(),
          metadata(document),
          vectorBased,
          vectorBased ? Optional.of(NO_TEXT) : Optional.empty());
    }
  }

  private static String text(PDDocument document, PdfOptions options) throws IOException {
    var stripper = new PDFTextStripper();
    stripper.setLineSeparator("\n");
    stripper.setEndPage(options.maxPages());
    var text = stripper.getText(document).strip();
    return options.mergePages() ? text.replaceAll("\\s+", " ") : text;
  }

  private static Map<String, String> metadata(PDDocument document) {
    var information = document.getDocumentInformation().getCOSObject();
    var metadata = new TreeMap<String, String>();
    for (var key : information.keySet()) {
      var value = information.getNameAsString(key);
      if (value != null) {
        metadata.put(key.getName(), value);
      }
    }
    return Collections.unmodifiableMap(metadata);
  }
}

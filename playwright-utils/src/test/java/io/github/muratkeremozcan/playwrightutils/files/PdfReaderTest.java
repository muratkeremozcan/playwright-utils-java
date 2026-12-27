package io.github.muratkeremozcan.playwrightutils.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PdfReaderTest {

  private static final String TEXT_SAMPLE = "simple.pdf";
  private static final String VECTOR_SAMPLE = "2024636.pdf";

  /** What the TypeScript reader returns for the text sample. */
  private static final String TEXT =
      """
      Adobe Acrobat PDF Files Adobe® Portable Document Format (PDF) is a universal file \
      format that preserves all of the fonts, formatting, colours and graphics of any \
      source document, regardless of the application and platform used to create it. Adobe \
      PDF is an ideal format for electronic document distribution as it overcomes the \
      problems commonly encountered with electronic file sharing. • Anyone, anywhere can \
      open a PDF file. All you need is the free Adobe Acrobat Reader. Recipients of other \
      file formats sometimes can't open files because they don't have the applications \
      used to create the documents. • PDF files always print correctly on any printing \
      device. • PDF files always display exactly as created, regardless of fonts, \
      software, and operating systems. Fonts, and graphics are not lost due to platform, \
      software, and version incompatibilities. • The free Acrobat Reader is easy to \
      download and can be freely distributed by anyone. • Compact PDF files are smaller \
      than their source files and download a page at a time for fast display on the Web.\
      """;

  @TempDir Path folder;

  @Test
  void readsTextPagesAndMetadataOfTheSampleFile() {
    var path = Samples.path(TEXT_SAMPLE);

    var pdf = PdfReader.read(path);

    assertThat(pdf.file()).isEqualTo(new FileDetails(path.toString(), TEXT_SAMPLE, "pdf"));
    assertThat(pdf.text())
        .contains("All you need is the free Adobe Acrobat Reader")
        .isEqualTo(TEXT);
    assertThat(pdf.pageCount()).isEqualTo(1);
    assertThat(pdf.metadata())
        .containsEntry("Title", "This is a test PDF file")
        .containsEntry("Author", "cdaily")
        .containsEntry("Creator", "Microsoft Word 8.0")
        .containsEntry("Producer", "Acrobat Distiller 4.0 for Windows")
        .containsEntry("CreationDate", "D:20000629102108+11'00'");
    assertThat(pdf.vectorBased()).isFalse();
    assertThat(pdf.extractionNotes()).isEmpty();
  }

  @Test
  void readsTheSameContentFromBytes() {
    var fromPath = PdfReader.read(Samples.path(TEXT_SAMPLE));

    var fromBytes = PdfReader.read(Samples.bytes(TEXT_SAMPLE));

    assertThat(fromBytes.text()).isEqualTo(fromPath.text());
    assertThat(fromBytes.metadata()).isEqualTo(fromPath.metadata());
    assertThat(fromBytes.file().path()).isEqualTo("<bytes>");
  }

  @Test
  void flagsTheVectorSampleAndExplainsIt() {
    var pdf = PdfReader.read(Samples.path(VECTOR_SAMPLE));

    assertThat(pdf.vectorBased()).isTrue();
    assertThat(pdf.extractionNotes())
        .hasValueSatisfying(notes ->
            assertThat(notes).contains("Text extraction from vector-based PDFs is not supported."));
    assertThat(pdf.text()).isEmpty();
    assertThat(pdf.pageCount()).isEqualTo(1);
    assertThat(pdf.metadata()).containsEntry("Producer", "jsPDF 2.5.1");
  }

  @Test
  void keepsLineAndPageBreaksWhenPagesAreNotMerged() throws IOException {
    var options = PdfOptions.builder().mergePages(false).build();

    assertThat(PdfReader.read(pages("one", "two"), options).text().lines())
        .containsExactly("one", "two");
    assertThat(PdfReader.read(pages("one", "two")).text()).isEqualTo("one two");
  }

  @Test
  void takesTextFromTheFirstPagesOnly() throws IOException {
    var options = PdfOptions.builder().maxPages(2).build();

    var pdf = PdfReader.read(pages("one", "two", "three"), options);

    assertThat(pdf.text()).isEqualTo("one two");
    assertThat(pdf.pageCount()).isEqualTo(3);
  }

  @Test
  void rejectsLessThanOnePage() {
    var builder = PdfOptions.builder();

    assertThatIllegalArgumentException().isThrownBy(() -> builder.maxPages(0));
  }

  @Test
  void namesTheMissingFile() {
    var path = folder.resolve("missing.pdf");

    assertThatThrownBy(() -> PdfReader.read(path))
        .isInstanceOf(PdfException.class)
        .hasMessageContaining(path.toString())
        .hasMessageContaining("does not exist");
  }

  @Test
  void namesTheCorruptFile() throws IOException {
    var text = Files.writeString(folder.resolve("text.pdf"), "not a document");
    var headerOnly = Files.writeString(folder.resolve("header.pdf"), "%PDF-1.3\n%%EOF");

    for (var path : List.of(text, headerOnly)) {
      assertThatThrownBy(() -> PdfReader.read(path))
          .isInstanceOf(PdfException.class)
          .hasMessageContaining(path.toString());
    }
  }

  private static byte[] pages(String... texts) throws IOException {
    try (var document = new PDDocument();
        var output = new ByteArrayOutputStream()) {
      for (var text : texts) {
        var page = new PDPage();
        document.addPage(page);
        try (var content = new PDPageContentStream(document, page)) {
          content.beginText();
          content.setFont(new PDType1Font(FontName.HELVETICA), 12);
          content.newLineAtOffset(50, 700);
          content.showText(text);
          content.endText();
        }
      }
      document.save(output);
      return output.toByteArray();
    }
  }
}

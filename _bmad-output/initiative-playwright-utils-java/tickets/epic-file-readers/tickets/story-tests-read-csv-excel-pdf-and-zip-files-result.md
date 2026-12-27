---
title: "Tests read CSV, Excel, PDF and ZIP files"
ticket: 1
status: built
interactive: false
review: "none"
baseline_revision: "d974e65dc7760da180a71f0236eca1e2057c9f79"
---

# Result

A test reads CSV, Excel, PDF and ZIP files with one static call per format, from a `Path` or a `byte[]`.

## Verification & AC Proof

Paths are inside `playwright-utils/src/main/java/io/github/muratkeremozcan/playwrightutils/files`. The TypeScript readers also ran on the five sample files, and the tests assert the values they returned.

| ID | Implementation (file:line) | Executed Test / Command | Observed Result |
| --- | --- | --- | --- |
| E07-REQ-01 | `CsvParsing.java:18` | `CsvReaderTest.readsHeadersAndRowsOfTheSampleFile` | Passed: 9 headers, 184 rows |
| E07-REQ-02 | `CsvReader.java:18` | `CsvReaderTest.readsTheSameRowsFromPathBytesAndText` | Passed |
| E07-REQ-03 | `CsvOptions.java`, `DelimiterDetector.java` | `CsvReaderTest`: `detectsTheDelimiter`, `usesTheGivenDelimiterWithoutDetection`, `decodesWithTheGivenEncoding`, `numbersTheColumnsWithoutHeaders`, `trimsUnlessToldOtherwise` | Passed |
| E07-REQ-04 | `XlsxParsing.java` | `XlsxReaderTest`: `readsTypedCellsOfTheSampleFile`, `readsEverySheetFromPathAndBytes` | Passed: 5,665 rows, 595 columns, `fraud_score` 0.9 in row 4 |
| E07-REQ-05 | `XlsxParsing.activeSheet` | `XlsxReaderTest.fallsBackToTheFirstSheetForAnUnknownName` | Passed |
| E07-REQ-06 | `PdfParsing.java` | `PdfReaderTest.readsTextPagesAndMetadataOfTheSampleFile` | Passed: text equals the TypeScript text, 1 page |
| E07-REQ-07 | `PdfParsing.java` | `PdfReaderTest.flagsTheVectorSampleAndExplainsIt` | Passed |
| E07-REQ-08 | `ZipReader.java` | `ZipReaderTest`: `listsTheEntriesOfTheSampleFile`, `extractsAnEntryThatTheCsvReaderAccepts` | Passed: 1,616 names, 382 bytes |
| E07-REQ-09 | `ZipReader.bytesOf` | `ZipReaderTest.namesTheMissingEntry` | Passed |
| E07-REQ-10 | `FileSource.attempt` | `namesTheMissingFile` and `namesTheCorruptFile` in all four reader tests | Passed |
| Optional libraries | `FileSource.attemptWith` | `OptionalLibrariesTest`, class loader that hides a library | Passed: each reader names its own coordinate, ZIP needs none, no public signature holds an `org.apache` type |
| INV-1 | Package `files` | `./gradlew :playwright-utils:pmdMain`, rule `ApiOnly` | No violation |
| INV-2 | No Java outside `playwright-utils` | `git status` | Confirmed |
| INV-3 | Tests read files from disk | `./gradlew :playwright-utils:test` with no backend | Passed |
| INV-4 | Package `files`, `docs/file-utils.md` | `git status` | Confirmed |
| INV-5 | Static methods without shared state | `ParallelReadsTest.returnsTheSameContentToEveryThread`: CSV, PDF and ZIP, 32 rounds on 8 threads | Passed. Excel was not read in parallel |
| INV-6 | All of the above | `make fix`, `make precommit` | Exit 0, 155 library tests passed, 50 of them in `files` |

The Java examples in `docs/file-utils.md` compile against this code.

## Rulings

- Ruling: CSV values are text and empty fields are null. The TypeScript documentation shows `age: '30'`, and `Map<String, String>` is the simplest type to assert on. If wrong, values need a conversion option.
- Ruling: Excel numbers are always `Double`, so a column never mixes types. If wrong, whole numbers need `Long`.
- Ruling: Excel dates are `LocalDateTime`, because a cell has no time zone. If wrong, callers must convert.
- Ruling: Every PDF without text is flagged as vector-based, as the requirement says. TypeScript flags only jsPDF files. If wrong, scanned PDFs need their own flag.
- Ruling: CSV bytes that do not fit the encoding are an error. TypeScript replaces them silently. If wrong, a file with stray bytes needs another encoding.
- Ruling: A missing library raises the format's own exception with the coordinate. If wrong, a separate exception type is needed.
- Ruling: `CsvReader.readContent(String)` has its own name, so a path passed as a string is never parsed as CSV text.
- Ruling: ZIP bytes go through a temporary copy of the archive, which is deleted after reading. `ZipFile` needs a file and is what detects a truncated archive. Entries are only returned as bytes.
- Ruling: There is no JUnit extension, because the readers are static methods without state. If wrong, an extension can wrap them.
- Ruling: The `includeFormulas` option is left out. The TypeScript documentation does not mention it.

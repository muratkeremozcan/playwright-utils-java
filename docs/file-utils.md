# File utils

Readers for CSV, Excel, PDF and ZIP files. Each one turns a file into values that a test can assert on.

| Format | Call | Result | Library to add |
| --- | --- | --- | --- |
| CSV | `CsvReader.read(...)` | `CsvFile` | `org.apache.commons:commons-csv` |
| Excel (`.xlsx`) | `XlsxReader.read(...)` | `XlsxFile` | `org.apache.poi:poi-ooxml` |
| PDF | `PdfReader.read(...)` | `PdfFile` | `org.apache.pdfbox:pdfbox` |
| ZIP | `ZipReader.read(...)`, `ZipReader.extract(...)` | `ZipArchive`, `byte[]` | none |

Add only the libraries for the formats you read:

```groovy
testImplementation 'org.apache.commons:commons-csv:1.14.1'
testImplementation 'org.apache.poi:poi-ooxml:6.0.1'
testImplementation 'org.apache.pdfbox:pdfbox:3.0.8'
```

If a library is missing, its reader throws an exception that names the coordinate to add.

## Plain use

Every reader accepts a `Path` or a `byte[]`. The CSV reader also accepts text.

```java
CsvFile fromPath = CsvReader.read(Path.of("downloads/export_alerts.csv"));
CsvFile fromBytes = CsvReader.read(bytes);
CsvFile fromText = CsvReader.readContent("name,age\nJohn,30");
```

Every result has a `file()` with the `path`, the `name` and the `extension`. For bytes, the path and name are `<bytes>`. For text, they are `<content>`.

## JUnit use

The readers are static methods without state, so they need no JUnit extension and are safe in parallel tests. Pass the body of a Playwright response straight to a reader:

```java
@Test
void exportsAlerts() {
  APIResponse response = request.get("/files/export_alerts.csv");

  CsvFile csv = CsvReader.read(response.body());

  assertThat(csv.headers()).contains("alert_id", "alert_status");
  assertThat(csv.rows().getFirst()).containsEntry("alert_status", "open");
}
```

## CSV

`headers()` lists the column names. `rows()` holds one `Map<String, String>` per row. Values stay text, and an empty field is null.

```java
CsvOptions options =
    CsvOptions.builder()
        .delimiter(";")
        .encoding(StandardCharsets.ISO_8859_1)
        .parseHeaders(true)
        .trim(false)
        .build();

CsvFile csv = CsvReader.read(path, options);
```

| Option | Default | Meaning |
| --- | --- | --- |
| `delimiter` | detected | Text between two fields. Detection chooses between comma, semicolon, tab and pipe |
| `encoding` | UTF-8 | Character set of a file or bytes |
| `parseHeaders` | `true` | The first row holds the column names. With `false`, `headers()` is empty and keys are `1`, `2`, `3` |
| `trim` | `true` | Remove white space around headers and values |

Empty lines are skipped. A blank header becomes `ColumnN`, where N is its position. A repeated header gets `_1`, `_2` and so on.

## Excel

`sheets()` holds every sheet, and `activeSheet()` is the first one unless you name another. If no sheet has that name, the first sheet is active.

```java
XlsxFile xlsx =
    XlsxReader.read(path, XlsxOptions.builder().sheetName("Transaction").build());

Map<String, Object> row = xlsx.activeSheet().rows().get(3);
assertThat(row.get("transaction_id")).isEqualTo("9d6110207aca");
assertThat(row.get("fraud_score")).isEqualTo(0.9);
```

| Option | Default | Meaning |
| --- | --- | --- |
| `sheetName` | first sheet | The sheet that `activeSheet()` returns |
| `parseHeaders` | `true` | The first row of each sheet holds the column names. With `false`, keys are `1`, `2`, `3` |

| Cell | Java value |
| --- | --- |
| Text | `String` |
| Number, whole numbers included | `Double` |
| Date or time | `LocalDateTime` |
| Boolean | `Boolean` |
| Formula | The result that Excel saved |
| Error | Its text, such as `#DIV/0!` |
| Empty | null |

Blank and repeated headers are named as in CSV. A blank row between two filled rows stays, with null in every column. Cells to the right of the last header are ignored.

The reader loads the whole workbook into memory. A sheet with 5,665 rows and 595 columns needs a heap of about 400 MB. Apache POI prints one line about a missing Log4j provider when the test classpath has none. The line does not affect the result.

## PDF

```java
PdfFile pdf = PdfReader.read(Path.of("downloads/simple.pdf"));

assertThat(pdf.pageCount()).isEqualTo(1);
assertThat(pdf.text()).contains("All you need is the free Adobe Acrobat Reader");
assertThat(pdf.metadata()).containsEntry("Title", "This is a test PDF file");
```

| Option | Default | Meaning |
| --- | --- | --- |
| `maxPages` | all pages | Take text from the first pages only. `pageCount()` still counts every page |
| `mergePages` | `true` | Return one line of text. With `false`, line and page breaks stay |

```java
PdfFile firstPages =
    PdfReader.read(path, PdfOptions.builder().maxPages(10).mergePages(false).build());
```

Some PDFs draw their letters as shapes or hold only images, so there is no text to extract. The reader does not throw for them. `text()` is empty, `vectorBased()` is true and `extractionNotes()` explains why:

```java
PdfFile pdf = PdfReader.read(Path.of("downloads/2024636.pdf"));

assertThat(pdf.vectorBased()).isTrue();
assertThat(pdf.extractionNotes()).isPresent();
```

`metadata()` holds the document information as the file stores it. Dates keep the PDF form, such as `D:20250618124301+02'00'`.

## ZIP

```java
Path path = Path.of("downloads/cases_export.zip");
String entry = "Case_53125_10-19-22_AM/Case_53125_10-19-22_AM_case_data.csv";

assertThat(ZipReader.read(path).entries()).contains(entry);

CsvFile csv = CsvReader.read(ZipReader.extract(path, entry));
assertThat(csv.rows().getFirst()).containsEntry("case_priority", "high");
```

`entries()` lists full names in the order of the archive, folders included. `extract` returns bytes and never writes an entry to disk. When the archive itself is a `byte[]`, the reader copies the archive to a temporary file while it reads and then deletes it.

## Errors

Each format has its own unchecked exception: `CsvException`, `XlsxException`, `PdfException` and `ZipException`. All extend `FileReadException`, which has the `path()`. The message names the format, the path and the problem:

```text
Cannot read CSV file downloads/export.csv: the file does not exist
Cannot read CSV file downloads/export.csv: row 2 has 1 values for 2 headers
Cannot read ZIP file downloads/cases.zip: it has no entry named report.csv
Cannot read PDF file downloads/report.pdf: a library is missing. Add org.apache.pdfbox:pdfbox to your test dependencies
```

A CSV file whose bytes do not fit the encoding, or whose row does not match the headers, is an error.

## Differences from TypeScript

- `handleDownload` is not included, because it waits for a browser page. Read the response body.
- Every reader accepts bytes. In TypeScript only `readCSV` does.
- CSV values stay text. TypeScript converts numbers, booleans and dates. Empty fields are null in both.
- `trim` applies to CSV values as well as headers. In TypeScript it trims headers.
- Excel dates are `LocalDateTime`, because a cell has no time zone. TypeScript returns a `Date` in UTC.
- Excel formulas give their saved result. There is no `includeFormulas` option.
- `maxPages` limits the PDF text. TypeScript accepts the option and ignores it.
- `vectorBased()` is true when the pages that were read hold no text. TypeScript sets `isVectorBased` only for files that jsPDF made.
- `ZipReader.extract` returns the entry's bytes directly. TypeScript returns them in an `extractedFiles` map.

---
id: 1
type: story
title: "Tests read CSV, Excel, PDF and ZIP files"
parent: epic-file-readers
covers: [E07-REQ-01, E07-REQ-02, E07-REQ-03, E07-REQ-04, E07-REQ-05, E07-REQ-06, E07-REQ-07, E07-REQ-08, E07-REQ-09, E07-REQ-10]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: ["1.1"]
refined: true
hitl: false
risk: low
---

# Tests read CSV, Excel, PDF and ZIP files

## Description

A test author reads any of the four formats from a path or bytes and gets typed content plus file details.

## Requirements

- **E07-REQ-01 — CSV rows:** The CSV reader shall return headers and one map per row.
- **E07-REQ-02 — CSV sources:** The CSV reader shall accept a path, a string or bytes.
- **E07-REQ-03 — CSV options:** The CSV reader shall honor delimiter, auto-detection, encoding, header and trim options.
- **E07-REQ-04 — Excel sheets:** The Excel reader shall return every sheet with typed cell values.
- **E07-REQ-05 — Active sheet:** IF the named sheet does not exist, THEN the Excel reader shall use the first sheet as active.
- **E07-REQ-06 — PDF text:** The PDF reader shall return text, page count and metadata.
- **E07-REQ-07 — Vector PDF:** IF a PDF has no extractable text, THEN the PDF reader shall flag it as vector-based without throwing.
- **E07-REQ-08 — ZIP entries:** The ZIP reader shall list entry names and extract a requested entry to bytes.
- **E07-REQ-09 — ZIP entry missing:** IF the requested entry is absent, THEN the ZIP reader shall throw an exception naming it.
- **E07-REQ-10 — Unreadable file:** IF a file is missing or corrupt, THEN each reader shall throw a format-specific exception with the path.

## Invariants & Boundaries

- Binding invariants: `INV-1` (api only), `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-5` (parallel safety), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E07-REQ-01 | `export_alerts.csv` | Headers and rows | JUnit |
| E07-REQ-02 | Same data, three forms | Same rows | JUnit |
| E07-REQ-03 | Semicolon file | Correct columns | JUnit |
| E07-REQ-04 | `transactions_export.xlsx` | Strings and numbers | JUnit |
| E07-REQ-05 | Unknown name | First sheet | JUnit |
| E07-REQ-06 | `simple.pdf` | Text and one page | JUnit |
| E07-REQ-07 | Vector sample | Flag and explanation | JUnit |
| E07-REQ-08 | `cases_export.zip` | Names and bytes | JUnit |
| E07-REQ-09 | Unknown entry | Name in message | JUnit |
| E07-REQ-10 | Missing and corrupt | Path in message | JUnit |

Verify: Reading the five sample files yields the values the TypeScript documentation shows for them.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-file-readers/epic-file-readers.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/file-utils.md
- code — ../playwright-utils/src/file-utils/core

---
type: epic
title: "Tests assert on downloaded files"
parent: initiative-playwright-utils-java
covers: [CAP-7]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
sources: []
companions: [_bmad-output/initiative-playwright-utils-java/contracts.md]
refined: true
risk: low
---

# Tests assert on downloaded files

## Description

Readers that turn CSV, XLSX, PDF and ZIP files into values a test can assert on.

## Outcome

A test author checks an exported file's contents in one call.

## Invariants

- **INV-1 — API only:** The library shall reference no Playwright `Page`, `BrowserContext` or `Browser` type.
- **INV-2 — Hand-written code:** Agents shall write no Java in `sample-app/backend` or `playwright-tests`.
- **INV-3 — Independent lanes:** Library checks shall pass without the sample backend running.
- **INV-4 — One owner per file:** Each story shall edit only the files that contracts.md assigns to it.
- **INV-5 — Parallel safety:** The library shall behave correctly when JUnit runs tests in parallel.
- **INV-6 — Quality gate:** Every story shall end with `make precommit` passing.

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

## Story Coverage Matrix

| Story | Outcome | Requirements Covered |
| --- | --- | --- |
| **7.1** | Tests read CSV, Excel, PDF and ZIP files | E07-REQ-01 to E07-REQ-10 |

## Done when

- All five sample files are read with the content the TypeScript readers return.

## Boundaries

- Non-goal: `handleDownload`, which waits for a browser download.

## References

- parent — _bmad-output/initiative-playwright-utils-java/initiative-playwright-utils-java.md, section Capabilities
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/file-utils.md
- code — ../playwright-utils/src/file-utils/core

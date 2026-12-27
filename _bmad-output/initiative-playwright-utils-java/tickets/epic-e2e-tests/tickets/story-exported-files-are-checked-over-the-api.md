---
id: 5
type: story
title: "Exported files are checked over the API"
parent: epic-e2e-tests
covers: [E10-REQ-22, E10-REQ-23]
invariants: [INV-2, INV-4, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: [1, "7.1"]
refined: true
hitl: true
risk: low
---

# Exported files are checked over the API

## Description

Murat writes tests that download each sample file through the API and assert on its content.

## Requirements

- **E10-REQ-22 — Four formats:** The suite shall download and assert on one CSV, Excel, PDF and ZIP file.
- **E10-REQ-23 — CSV inside ZIP:** The suite shall extract a CSV from the ZIP and read it from bytes.

## Invariants & Boundaries

- Binding invariants: `INV-2` (hand-written code), `INV-4` (one owner per file), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E10-REQ-22 | Four downloads | Known values found | Hand-written Playwright test |
| E10-REQ-23 | `cases_export.zip` | Rows returned | Hand-written Playwright test |

Verify: One test per format passes, and the ZIP test reads a CSV from inside the archive.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-e2e-tests/epic-e2e-tests.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../playwright-utils/playwright/tests
- code — ../playwright-utils/playwright/support

## Notes

- Murat writes the Java. An agent may explain, review or point to the TypeScript source when asked.
- TypeScript reference: the API-triggered download example in `docs/file-utils.md`.

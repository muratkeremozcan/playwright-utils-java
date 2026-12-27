---
type: epic
title: "Tests explain themselves through log"
parent: initiative-playwright-utils-java
covers: [CAP-2]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
sources: []
companions: [_bmad-output/initiative-playwright-utils-java/contracts.md]
refined: true
risk: low
---

# Tests explain themselves through log

## Description

The `log` utility: leveled console and per-test file logging, plus named steps.

## Outcome

A test author reads what a test did, in order, from the console or from one file per test.

## Invariants

- **INV-1 — API only:** The library shall reference no Playwright `Page`, `BrowserContext` or `Browser` type.
- **INV-2 — Hand-written code:** Agents shall write no Java in `sample-app/backend` or `playwright-tests`.
- **INV-3 — Independent lanes:** Library checks shall pass without the sample backend running.
- **INV-4 — One owner per file:** Each story shall edit only the files that contracts.md assigns to it.
- **INV-5 — Parallel safety:** The library shall behave correctly when JUnit runs tests in parallel.
- **INV-6 — Quality gate:** Every story shall end with `make precommit` passing.

## Requirements

- **E02-REQ-01 — Levels:** The log utility shall offer info, step, success, warning, error and debug methods.
- **E02-REQ-02 — Level filter:** WHILE a minimum level is configured, the log utility shall drop entries below it.
- **E02-REQ-03 — Objects:** WHEN a caller logs an object, the log utility shall print it as formatted JSON.
- **E02-REQ-04 — Per-test file:** WHERE file logging is enabled, the log utility shall write each test's entries to its own file.
- **E02-REQ-05 — Consolidated file:** WHERE consolidated logging is enabled, the log utility shall write all entries to one file.
- **E02-REQ-06 — Clean files:** The log utility shall strip color codes from file output.
- **E02-REQ-07 — Worker label:** WHILE tests run in parallel, the log utility shall prefix each entry with its worker id.
- **E02-REQ-08 — Per-call override:** WHEN a call passes options, the log utility shall apply them to that call only.
- **E02-REQ-09 — Kill switches:** WHERE `SILENT`, `DISABLE_CONSOLE_LOGS` or `DISABLE_FILE_LOGS` is `true`, the log utility shall suppress the matching output.
- **E02-REQ-10 — Step wrapper:** WHEN a caller wraps a function in a step, the wrapper shall return the function's result.
- **E02-REQ-11 — Step failure:** IF a wrapped function throws, THEN the wrapper shall log the step name and rethrow the original exception.

## Story Coverage Matrix

| Story | Outcome | Requirements Covered |
| --- | --- | --- |
| **2.1** | Tests log leveled messages, steps and files | E02-REQ-01 to E02-REQ-11 |

## Done when

- All six levels, object logging, file logging and nested steps work from a JUnit test.
- Other library features log through this implementation once it is on the classpath.

## Boundaries

- Non-goal: Playwright report steps. Playwright Java has no `test.step`; a step is a log entry with timing.
- Non-goal: `methodTestStep`. Java has no equivalent decorator; the function wrapper covers it.

## References

- parent — _bmad-output/initiative-playwright-utils-java/initiative-playwright-utils-java.md, section Capabilities
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/log.md
- code — ../playwright-utils/src/log

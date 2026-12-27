---
id: 1
type: story
title: "Tests log leveled messages, steps and files"
parent: epic-logging
covers: [E02-REQ-01, E02-REQ-02, E02-REQ-03, E02-REQ-04, E02-REQ-05, E02-REQ-06, E02-REQ-07, E02-REQ-08, E02-REQ-09, E02-REQ-10, E02-REQ-11]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: ["1.1"]
refined: true
hitl: false
risk: low
---

# Tests log leveled messages, steps and files

## Description

A test author logs messages, objects and named steps, and finds them in the console and in a per-test log file.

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

## Invariants & Boundaries

- Binding invariants: `INV-1` (api only), `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-5` (parallel safety), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E02-REQ-01 | Call each | Six distinct entries | JUnit |
| E02-REQ-02 | Minimum `warning`, log info | No output | JUnit |
| E02-REQ-03 | A record | Its fields as JSON | JUnit |
| E02-REQ-04 | Two parallel tests | Two files, no mixed lines | JUnit |
| E02-REQ-05 | Two tests | One file | JUnit |
| E02-REQ-06 | Colored entry | No escape codes | JUnit |
| E02-REQ-07 | Two threads | Distinct prefixes | JUnit |
| E02-REQ-08 | Console off for one call | Next call prints | JUnit |
| E02-REQ-09 | Each variable | Matching sink silent | JUnit |
| E02-REQ-10 | Supplier returning 42 | 42 and a step entry | JUnit |
| E02-REQ-11 | Throwing supplier | Error entry, same exception | JUnit |

Verify: A sample test with nested steps prints them in order and leaves one readable log file named after the test.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-logging/epic-logging.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/log.md
- code — ../playwright-utils/src/log

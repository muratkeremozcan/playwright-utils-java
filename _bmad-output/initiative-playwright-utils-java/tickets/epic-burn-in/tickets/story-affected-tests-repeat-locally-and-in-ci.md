---
id: 2
type: story
title: "Affected tests repeat locally and in CI"
parent: epic-burn-in
covers: [E08-REQ-08, E08-REQ-09, E08-REQ-10, E08-REQ-11, E08-REQ-12, E08-REQ-13, E08-REQ-14]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: [1]
refined: true
hitl: false
risk: medium
---

# Affected tests repeat locally and in CI

## Description

A contributor runs one command, or CI runs it on a pull request, and each affected test repeats until it proves stable or fails.

## Requirements

- **E08-REQ-08 — Repeat:** WHEN burn-in runs, the runner shall execute each selected test three times by default.
- **E08-REQ-09 — Fail on flake:** IF any repetition fails, THEN the runner shall exit non-zero.
- **E08-REQ-10 — Nothing affected:** IF no test is affected, THEN the runner shall exit zero without starting tests.
- **E08-REQ-11 — Config file:** The runner shall read patterns, repeats and percentage from a config file in `config/`.
- **E08-REQ-12 — Shards:** WHERE a shard is given, the runner shall run a disjoint group balanced by test count.
- **E08-REQ-13 — Bad shard:** IF a shard value is invalid, THEN the runner shall fail before any analysis.
- **E08-REQ-14 — CI job:** WHEN a pull request opens, CI shall run burn-in against its base branch.

## Invariants & Boundaries

- Binding invariants: `INV-1` (api only), `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-5` (parallel safety), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E08-REQ-08 | One stable test | Three executions | CLI |
| E08-REQ-09 | Fails on second run | Non-zero exit | CLI |
| E08-REQ-10 | Docs change | Zero, message | CLI |
| E08-REQ-11 | Repeat 5 | Five executions | CLI |
| E08-REQ-12 | `1/2` and `2/2` | Union complete, no overlap | JUnit |
| E08-REQ-13 | `3/2` | Error, no analysis | JUnit |
| E08-REQ-14 | PR editing one test | Job repeats that test | CLI |

Verify: A test that fails one time in three makes `make burn-in` exit non-zero; a stable one passes three times.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-burn-in/epic-burn-in.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/burn-in.md
- code — ../playwright-utils/src/burn-in

## Notes

- Adds its own workflow file, so it does not touch the one from 1.2.

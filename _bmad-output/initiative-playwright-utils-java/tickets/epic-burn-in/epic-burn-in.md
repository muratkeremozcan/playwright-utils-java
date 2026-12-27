---
type: epic
title: "Changed tests are burned in before merge"
parent: initiative-playwright-utils-java
covers: [CAP-8]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
sources: []
companions: [_bmad-output/initiative-playwright-utils-java/contracts.md]
refined: true
risk: medium
---

# Changed tests are burned in before merge

## Description

Burn-in: find the tests a change can affect and repeat only those.

## Outcome

A contributor catches a flaky test on the pull request that introduced it.

## Invariants

- **INV-1 — API only:** The library shall reference no Playwright `Page`, `BrowserContext` or `Browser` type.
- **INV-2 — Hand-written code:** Agents shall write no Java in `sample-app/backend` or `playwright-tests`.
- **INV-3 — Independent lanes:** Library checks shall pass without the sample backend running.
- **INV-4 — One owner per file:** Each story shall edit only the files that contracts.md assigns to it.
- **INV-5 — Parallel safety:** The library shall behave correctly when JUnit runs tests in parallel.
- **INV-6 — Quality gate:** Every story shall end with `make precommit` passing.

## Requirements

- **E08-REQ-01 — Changed files:** The analyzer shall collect committed, staged, unstaged and untracked changes against the base branch.
- **E08-REQ-02 — Transitive reach:** The analyzer shall select every test class that depends on a changed class at any depth.
- **E08-REQ-03 — Changed test:** WHEN a test class changes, the analyzer shall select it.
- **E08-REQ-04 — Skip patterns:** The analyzer shall ignore changed files that match a skip pattern.
- **E08-REQ-05 — Sampling:** WHERE a percentage is configured, the analyzer shall select that share of the affected tests.
- **E08-REQ-06 — Graph failure:** IF class dependencies cannot be read, THEN the analyzer shall warn and select only the changed test classes.
- **E08-REQ-07 — Missing base:** IF the base branch does not exist, THEN the analyzer shall fail and name it.
- **E08-REQ-08 — Repeat:** WHEN burn-in runs, the runner shall execute each selected test three times by default.
- **E08-REQ-09 — Fail on flake:** IF any repetition fails, THEN the runner shall exit non-zero.
- **E08-REQ-10 — Nothing affected:** IF no test is affected, THEN the runner shall exit zero without starting tests.
- **E08-REQ-11 — Config file:** The runner shall read patterns, repeats and percentage from a config file in `config/`.
- **E08-REQ-12 — Shards:** WHERE a shard is given, the runner shall run a disjoint group balanced by test count.
- **E08-REQ-13 — Bad shard:** IF a shard value is invalid, THEN the runner shall fail before any analysis.
- **E08-REQ-14 — CI job:** WHEN a pull request opens, CI shall run burn-in against its base branch.

## Story Coverage Matrix

| Story | Outcome | Requirements Covered |
| --- | --- | --- |
| **8.1** | A change maps to the tests it affects | E08-REQ-01 to E08-REQ-07 |
| **8.2** | Affected tests repeat locally and in CI | E08-REQ-08 to E08-REQ-14 |

## Done when

- `make burn-in` repeats exactly the affected test classes.
- A change to docs or config runs nothing.

## Boundaries

- Non-goal: Playwright's `--only-changed` fallback, which the Java runner lacks. The fallback here runs changed test classes only.

## References

- parent — _bmad-output/initiative-playwright-utils-java/initiative-playwright-utils-java.md, section Capabilities
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/burn-in.md
- code — ../playwright-utils/src/burn-in

## Notes

- Decision: 2026-12-27 — the Java version reads compiled class dependencies, since the TypeScript import graph has no Java counterpart.

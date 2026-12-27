---
id: 1
type: story
title: "A change maps to the tests it affects"
parent: epic-burn-in
covers: [E08-REQ-01, E08-REQ-02, E08-REQ-03, E08-REQ-04, E08-REQ-05, E08-REQ-06, E08-REQ-07]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: ["1.1"]
refined: true
hitl: false
risk: medium
---

# A change maps to the tests it affects

## Description

Given a base branch, the analyzer returns the test classes that reach any changed class, directly or through helpers.

## Requirements

- **E08-REQ-01 — Changed files:** The analyzer shall collect committed, staged, unstaged and untracked changes against the base branch.
- **E08-REQ-02 — Transitive reach:** The analyzer shall select every test class that depends on a changed class at any depth.
- **E08-REQ-03 — Changed test:** WHEN a test class changes, the analyzer shall select it.
- **E08-REQ-04 — Skip patterns:** The analyzer shall ignore changed files that match a skip pattern.
- **E08-REQ-05 — Sampling:** WHERE a percentage is configured, the analyzer shall select that share of the affected tests.
- **E08-REQ-06 — Graph failure:** IF class dependencies cannot be read, THEN the analyzer shall warn and select only the changed test classes.
- **E08-REQ-07 — Missing base:** IF the base branch does not exist, THEN the analyzer shall fail and name it.

## Invariants & Boundaries

- Binding invariants: `INV-1` (api only), `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-5` (parallel safety), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E08-REQ-01 | One of each | Four files | JUnit |
| E08-REQ-02 | Helper of a helper | Test selected | JUnit |
| E08-REQ-03 | Edited test | Test selected | JUnit |
| E08-REQ-04 | `docs/log.md` | Nothing selected | JUnit |
| E08-REQ-05 | 50% of four | Two | JUnit |
| E08-REQ-06 | No compiled classes | Warning, changed tests | JUnit |
| E08-REQ-07 | Unknown branch | Name in message | JUnit |

Verify: In a fixture project, changing a helper used by two of five test classes selects exactly those two.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-burn-in/epic-burn-in.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/burn-in.md
- code — ../playwright-utils/src/burn-in

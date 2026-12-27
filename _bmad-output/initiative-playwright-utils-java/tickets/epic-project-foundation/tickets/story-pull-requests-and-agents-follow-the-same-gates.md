---
id: 2
type: story
title: "Pull requests and agents follow the same gates"
parent: epic-project-foundation
covers: [E01-REQ-15, E01-REQ-16, E01-REQ-17, E01-REQ-18, E01-REQ-19, E01-REQ-20, E01-REQ-21]
invariants: [INV-2, INV-3, INV-4, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: [1]
refined: true
hitl: false
risk: low
---

# Pull requests and agents follow the same gates

## Description

CI runs the same make targets on every pull request, and AGENTS.md tells coding agents which folders are hand-written.

## Requirements

- **E01-REQ-15 — PR gate:** WHEN a pull request opens, CI shall run formatting, lint, build and unit tests on JDK 21.
- **E01-REQ-16 — E2E job:** WHERE `playwright-tests` contains test classes, CI shall start the backend before running them.
- **E01-REQ-17 — Empty E2E module:** WHERE `playwright-tests` contains no test classes, CI shall skip the E2E job.
- **E01-REQ-18 — Reports kept:** IF a CI check fails, THEN CI shall upload the test and lint reports.
- **E01-REQ-19 — Secret scan:** CI shall scan each pull request for committed secrets.
- **E01-REQ-20 — Agent boundaries:** AGENTS.md shall state that agents write no Java in `sample-app/backend` or `playwright-tests`.
- **E01-REQ-21 — Dependency updates:** Dependabot shall propose Gradle and GitHub Actions updates.

## Invariants & Boundaries

- Binding invariants: `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E01-REQ-15 | PR with a failing test | Red check | CLI |
| E01-REQ-16 | Module with one test | Job boots backend, runs test | CLI |
| E01-REQ-17 | Empty module | Job skipped, PR green | CLI |
| E01-REQ-18 | Failing run | Reports downloadable | CLI |
| E01-REQ-19 | PR with a fake token | Red check | CLI |
| E01-REQ-20 | Read AGENTS.md | Rule present with both paths | Manual |
| E01-REQ-21 | Read the config | Both ecosystems listed | Manual |

Verify: A pull request with a failing library test shows a red check; fixing it turns the check green.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-project-foundation/epic-project-foundation.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../../examples/java, Makefile, build.gradle, config/, .githooks/
- code — ../playwright-utils, src/internal/logger.ts

## Notes

- Waits on 1.1 because: CI calls its make targets.
- Needs a GitHub remote. Murat decides the org and repo name.

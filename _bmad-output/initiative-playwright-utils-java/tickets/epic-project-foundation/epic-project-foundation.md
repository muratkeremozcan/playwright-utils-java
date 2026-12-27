---
type: epic
title: "The repo builds, checks and wires every module"
parent: initiative-playwright-utils-java
covers: [CAP-1]
invariants: [INV-2, INV-3, INV-4, INV-6]
sources: []
companions: [_bmad-output/initiative-playwright-utils-java/contracts.md]
refined: true
risk: high
---

# The repo builds, checks and wires every module

## Description

The Java DX from the practice repo, moved to a multi-module Gradle build, plus the shared seams that let every library feature start at the same time.

## Outcome

A contributor runs the same make commands as in the Java practice repo, and nine later stories start in parallel without touching shared files.

## Invariants

- **INV-2 — Hand-written code:** Agents shall write no Java in `sample-app/backend` or `playwright-tests`.
- **INV-3 — Independent lanes:** Library checks shall pass without the sample backend running.
- **INV-4 — One owner per file:** Each story shall edit only the files that contracts.md assigns to it.
- **INV-6 — Quality gate:** Every story shall end with `make precommit` passing.

## Requirements

- **E01-REQ-01 — Module layout:** The build shall contain the modules `playwright-utils`, `sample-app/backend` and `playwright-tests`.
- **E01-REQ-02 — Practice-repo commands:** The Makefile shall provide every target that contracts.md lists.
- **E01-REQ-03 — Backend targets:** WHEN a contributor runs `make dev`, the Makefile shall start `sample-app/backend` on port 3001.
- **E01-REQ-04 — Formatting gate:** IF a Java file differs from Google Java Format, THEN `make format` shall exit non-zero.
- **E01-REQ-05 — Static analysis gate:** IF Checkstyle, PMD or SpotBugs reports a violation, THEN `make lint` shall exit non-zero.
- **E01-REQ-06 — Offline style rules:** The build shall read all lint configuration from files in the repo.
- **E01-REQ-07 — Pre-commit hook:** WHEN a contributor commits after `scripts/setup-hooks.sh`, the hook shall run `make fix` and `make precommit`.
- **E01-REQ-08 — Java toolchain:** The build shall compile with a Java 21 toolchain.
- **E01-REQ-09 — Pinned dependencies:** The version catalog shall declare every library dependency listed in contracts.md.
- **E01-REQ-10 — Internal logger seam:** The internal logger shall print to the console until a feature registers an implementation.
- **E01-REQ-11 — Request context seam:** WHEN tests run on several threads, the runtime shall give each thread its own Playwright instance.
- **E01-REQ-12 — Base URL resolution:** The runtime shall read the base URL from JUnit parameter `playwright-utils.base-url`, then from `BASE_URL`.
- **E01-REQ-13 — No browser download:** The build shall run all library checks without downloading a browser.
- **E01-REQ-14 — Download fixtures:** The backend resources shall contain the five sample files from the TypeScript sample app.
- **E01-REQ-15 — PR gate:** WHEN a pull request opens, CI shall run formatting, lint, build and unit tests on JDK 21.
- **E01-REQ-16 — E2E job:** WHERE `playwright-tests` contains test classes, CI shall start the backend before running them.
- **E01-REQ-17 — Empty E2E module:** WHERE `playwright-tests` contains no test classes, CI shall skip the E2E job.
- **E01-REQ-18 — Reports kept:** IF a CI check fails, THEN CI shall upload the test and lint reports.
- **E01-REQ-19 — Secret scan:** CI shall scan each pull request for committed secrets.
- **E01-REQ-20 — Agent boundaries:** AGENTS.md shall state that agents write no Java in `sample-app/backend` or `playwright-tests`.
- **E01-REQ-21 — Dependency updates:** Dependabot shall propose Gradle and GitHub Actions updates.

## Story Coverage Matrix

| Story | Outcome | Requirements Covered |
| --- | --- | --- |
| **1.1** | One command builds and checks every module | E01-REQ-01 to E01-REQ-14 |
| **1.2** | Pull requests and agents follow the same gates | E01-REQ-15 to E01-REQ-21 |

## Done when

- `make precommit` passes on a fresh clone with JDK 21.
- A pull request with a formatting, lint or test failure is blocked by CI.
- Every package, dependency and docs page listed in contracts.md exists, so no feature story edits a shared build file.

## Boundaries

- Non-goal: any feature behavior. Feature packages hold only `package-info.java` until their story lands.
- Non-goal: Java code in `sample-app/backend` or `playwright-tests`; this epic creates only their build files and resources.

## References

- parent — _bmad-output/initiative-playwright-utils-java/initiative-playwright-utils-java.md, section Capabilities
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../../examples/java, Makefile, build.gradle, config/, .githooks/
- code — ../playwright-utils, src/internal/logger.ts

## Notes

- Decision: 2026-12-27 — setup is its own story, against the usual fold-into-first-journey rule, because Murat asked for parallel library and DX work and it needs one owner for shared files.

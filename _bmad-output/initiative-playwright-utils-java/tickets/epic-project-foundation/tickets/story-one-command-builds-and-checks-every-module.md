---
id: 1
type: story
title: "One command builds and checks every module"
parent: epic-project-foundation
covers: [E01-REQ-01, E01-REQ-02, E01-REQ-03, E01-REQ-04, E01-REQ-05, E01-REQ-06, E01-REQ-07, E01-REQ-08, E01-REQ-09, E01-REQ-10, E01-REQ-11, E01-REQ-12, E01-REQ-13, E01-REQ-14]
invariants: [INV-2, INV-3, INV-4, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: []
refined: true
hitl: false
risk: high
---

# One command builds and checks every module

## Description

A contributor clones the repo and runs the practice repo's make targets across the library, backend and test modules. The shared logger, request-context and docs seams exist for feature stories to build on.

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

## Invariants & Boundaries

- Binding invariants: `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E01-REQ-01 | `./gradlew projects` | Three modules listed | CLI |
| E01-REQ-02 | `make -n` for each target | No target missing | CLI |
| E01-REQ-03 | `make -n dev` | Backend run task is invoked | CLI |
| E01-REQ-04 | Misformatted file | Non-zero exit, file named | CLI |
| E01-REQ-05 | Unused private field | Non-zero exit | CLI |
| E01-REQ-06 | `./gradlew lint --offline` with warm cache | Passes | CLI |
| E01-REQ-07 | Commit with a failing test | Commit blocked | CLI |
| E01-REQ-08 | Default JDK is 23 | Class files target 21 | CLI |
| E01-REQ-09 | Read `gradle/libs.versions.toml` | All entries pinned | CLI |
| E01-REQ-10 | No implementation registered | Message on stdout | JUnit |
| E01-REQ-11 | Two parallel test classes | Two instances, both closed | JUnit |
| E01-REQ-12 | Both set; one set; none set | Parameter; env value; empty | JUnit |
| E01-REQ-13 | Empty browser cache, `make test` | Passes, cache still empty | CLI |
| E01-REQ-14 | List `static/files` | Five files, same checksums | CLI |

Verify: On a fresh clone, `make build`, `make test`, `make lint` and `make precommit` exit 0, and a deliberately misformatted file makes `make format` fail.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-project-foundation/epic-project-foundation.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../../examples/java, Makefile, build.gradle, config/, .githooks/
- code — ../playwright-utils, src/internal/logger.ts

## Notes

- Decision: 2026-12-27 — this is Murat's personal package. Group id `io.github.muratkeremozcan`, base package `io.github.muratkeremozcan.playwrightutils`.
- Assumption: Jackson 3, JUnit 5 and the newest stable Playwright Java are mutually compatible with Spring Boot 4. This story proves it by resolving and compiling all modules.
- The directory is not a git repository yet. `git init` and the first local commit are part of this story. Creating a remote or pushing is not.
- License: Apache-2.0. The TypeScript library this ports is Apache-2.0, so a NOTICE file credits it.
- Vendor the Checkstyle config into `config/`; the practice repo downloads it during the build.

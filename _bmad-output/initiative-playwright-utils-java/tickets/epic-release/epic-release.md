---
type: epic
title: "Other projects can depend on the library"
parent: initiative-playwright-utils-java
covers: [CAP-11]
invariants: [INV-2, INV-3, INV-4, INV-6]
sources: []
companions: [_bmad-output/initiative-playwright-utils-java/contracts.md]
refined: true
risk: medium
---

# Other projects can depend on the library

## Description

One published artifact with documentation that reads like the TypeScript library's.

## Outcome

A Java team adds one dependency and writes its first API test from the README.

## Invariants

- **INV-2 — Hand-written code:** Agents shall write no Java in `sample-app/backend` or `playwright-tests`.
- **INV-3 — Independent lanes:** Library checks shall pass without the sample backend running.
- **INV-4 — One owner per file:** Each story shall edit only the files that contracts.md assigns to it.
- **INV-6 — Quality gate:** Every story shall end with `make precommit` passing.

## Requirements

- **E11-REQ-01 — Local publish:** WHEN a contributor runs `make publish-local`, the build shall publish jar, sources, Javadoc and POM to the local Maven repository.
- **E11-REQ-02 — Lean dependencies:** The POM shall mark schema, Excel, PDF and CSV libraries as optional.
- **E11-REQ-03 — Missing optional library:** IF a feature's optional library is absent, THEN that feature shall name the dependency to add.
- **E11-REQ-04 — Consumer check:** CI shall build and run a separate consumer project against the locally published artifact.
- **E11-REQ-05 — Compiled examples:** The build shall compile every Java example in README and docs.
- **E11-REQ-06 — Migration table:** The README shall map each TypeScript utility to its Java counterpart or its reason for omission.
- **E11-REQ-07 — Tagged release:** WHEN Murat approves a version tag, CI shall publish signed artifacts for that version.
- **E11-REQ-08 — Tested release:** IF any check fails on the tagged commit, THEN CI shall publish nothing.
- **E11-REQ-09 — Release notes:** WHEN a version is published, the release workflow shall create notes from Conventional Commits.

## Story Coverage Matrix

| Story | Outcome | Requirements Covered |
| --- | --- | --- |
| **11.1** | A separate project uses the library from its README | E11-REQ-01 to E11-REQ-06 |
| **11.2** | Version one is public | E11-REQ-07 to E11-REQ-09 |

## Done when

- A separate project resolves the released version and runs the README example.
- Every feature has a docs page with Java examples that compile.

## Boundaries

- Non-goal: a hosted docs site.

## References

- parent — _bmad-output/initiative-playwright-utils-java/initiative-playwright-utils-java.md, section Capabilities
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../playwright-utils, README.md, docs/, package.json exports

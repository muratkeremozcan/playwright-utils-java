---
id: 1
type: story
title: "A separate project uses the library from its README"
parent: epic-release
covers: [E11-REQ-01, E11-REQ-02, E11-REQ-03, E11-REQ-04, E11-REQ-05, E11-REQ-06]
invariants: [INV-2, INV-3, INV-4, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: ["1.2", "2.1", "3.2", "4.2", "5.3", "6.2", "7.1", "8.2"]
refined: true
hitl: false
risk: medium
---

# A separate project uses the library from its README

## Description

A new Gradle project adds the locally published artifact, copies the README example, and it runs.

## Requirements

- **E11-REQ-01 — Local publish:** WHEN a contributor runs `make publish-local`, the build shall publish jar, sources, Javadoc and POM to the local Maven repository.
- **E11-REQ-02 — Lean dependencies:** The POM shall mark schema, Excel, PDF and CSV libraries as optional.
- **E11-REQ-03 — Missing optional library:** IF a feature's optional library is absent, THEN that feature shall name the dependency to add.
- **E11-REQ-04 — Consumer check:** CI shall build and run a separate consumer project against the locally published artifact.
- **E11-REQ-05 — Compiled examples:** The build shall compile every Java example in README and docs.
- **E11-REQ-06 — Migration table:** The README shall map each TypeScript utility to its Java counterpart or its reason for omission.

## Invariants & Boundaries

- Binding invariants: `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E11-REQ-01 | Run it | Four files | CLI |
| E11-REQ-02 | Consumer without them | Core features work | CLI |
| E11-REQ-03 | Read XLSX without it | Coordinate in message | JUnit |
| E11-REQ-04 | Broken POM | Red check | CLI |
| E11-REQ-05 | Broken example | Build fails | CLI |
| E11-REQ-06 | Read it | Ten utilities listed | Manual |

Verify: A consumer project outside this build passes its README test using only the locally published artifact.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-release/epic-release.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../playwright-utils, README.md, docs/, package.json exports

## Notes

- Needs no hand-written code, so it can finish before the backend and E2E epics.

---
id: 2
type: story
title: "Version one is public"
parent: epic-release
covers: [E11-REQ-07, E11-REQ-08, E11-REQ-09]
invariants: [INV-2, INV-3, INV-4, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: [1, "10.2", "10.3", "10.4", "10.5"]
refined: true
hitl: true
risk: high
---

# Version one is public

## Description

A tagged release publishes signed artifacts. Murat supplies the namespace, signing key and publish approval.

## Requirements

- **E11-REQ-07 — Tagged release:** WHEN Murat approves a version tag, CI shall publish signed artifacts for that version.
- **E11-REQ-08 — Tested release:** IF any check fails on the tagged commit, THEN CI shall publish nothing.
- **E11-REQ-09 — Release notes:** WHEN a version is published, the release workflow shall create notes from Conventional Commits.

## Invariants & Boundaries

- Binding invariants: `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E11-REQ-07 | Tag `v1.0.0` | Artifacts available | Manual |
| E11-REQ-08 | Failing test | No artifact | CLI |
| E11-REQ-09 | Release | Notes listed | Manual |

Verify: A clean project resolves the released version from the public repository.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-release/epic-release.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../playwright-utils, README.md, docs/, package.json exports

## Notes

- Open question: Maven Central, GitHub Packages, or both? Maven Central needs a verified namespace.
- Extra check beyond the criteria: a dry-run release to a staging repository first.

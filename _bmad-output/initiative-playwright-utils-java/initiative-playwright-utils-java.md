---
type: initiative
title: "Java teams test APIs with playwright-utils"
sources: []
companions: [_bmad-output/initiative-playwright-utils-java/contracts.md]
risk: high
---

# Java teams test APIs with playwright-utils

## Description

A Java version of `playwright-utils` for API end-to-end testing. It should feel like the TypeScript library to use and like Murat's Java practice repo to work in. Agents write the library; Murat hand-writes the sample backend and the Playwright tests for practice.

## Outcome

A Java test author gets the TypeScript library's API-testing utilities from one dependency, proven by a real suite against a real backend.

## Capabilities

| ID | Capability | Owning epic (Java written by) |
| --- | --- | --- |
| CAP-1 | The repo builds, checks and wires every module | epic-project-foundation (LLM) |
| CAP-2 | Tests explain themselves through log | epic-logging (LLM) |
| CAP-3 | Tests call APIs in one typed line | epic-api-request (LLM) |
| CAP-4 | Tests validate responses against schemas | epic-schema-validation (LLM) |
| CAP-5 | Tests wait for events and webhooks | epic-async-outcomes (LLM) |
| CAP-6 | Tests reuse logins safely | epic-auth-session (LLM) |
| CAP-7 | Tests assert on downloaded files | epic-file-readers (LLM) |
| CAP-8 | Changed tests are burned in before merge | epic-burn-in (LLM) |
| CAP-9 | A Java movie API to test against | epic-sample-backend (Murat) |
| CAP-10 | Playwright Java tests prove the library | epic-e2e-tests (Murat) |
| CAP-11 | Other projects can depend on the library | epic-release (LLM) |

## Invariants

- **INV-1 — API only:** The library shall reference no Playwright `Page`, `BrowserContext` or `Browser` type.
- **INV-2 — Hand-written code:** Agents shall write no Java in `sample-app/backend` or `playwright-tests`.
- **INV-3 — Independent lanes:** Library checks shall pass without the sample backend running.
- **INV-4 — One owner per file:** Each story shall edit only the files that contracts.md assigns to it.
- **INV-5 — Parallel safety:** The library shall behave correctly when JUnit runs tests in parallel.
- **INV-6 — Quality gate:** Every story shall end with `make precommit` passing.

## Done when

- Every in-scope utility in contracts.md works from a JUnit test and as a plain call.
- The in-scope TypeScript API test scenarios pass in Java against the Java backend.
- A separate project resolves the released version and runs the README example.
- Murat wrote every Java file in `sample-app/backend` and `playwright-tests`.

## Boundaries

- Non-goal: UI utilities: `intercept-network-call`, `network-recorder`, `network-error-monitor`.
- Non-goal: UI parts of kept utilities: request cards, browser sessions, `handleDownload`.
- Non-goal: the UI sample app.
- Non-goal: Zod and `test.step`, which have no Java counterpart.

## References

- companion — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../playwright-utils, the behavior reference
- code — ../../examples/java, the DX reference

## Notes

- Decision: 2026-12-27 — scope, UI exclusions and hand-written areas come from Murat's request.
- Decision: 2026-12-27 — no separate PRD or architecture document: the TypeScript library settles behavior, and contracts.md settles shared decisions.
- Decision: 2026-12-27 — burn-in is in scope, confirmed by Murat.
- Decision: 2026-12-27 — Murat approved the split and all stories.
- Decision: 2026-12-27 — this is Murat's personal package, published under `io.github.muratkeremozcan`.
- Open question: where will the library be published? Needed only for 11.2.

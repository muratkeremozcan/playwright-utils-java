---
id: 2
type: story
title: "Movie CRUD is covered for every role"
parent: epic-e2e-tests
covers: [E10-REQ-06, E10-REQ-07, E10-REQ-08, E10-REQ-09, E10-REQ-10, E10-REQ-11]
invariants: [INV-2, INV-4, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: [1, "3.2"]
refined: true
hitl: true
risk: low
---

# Movie CRUD is covered for every role

## Description

Murat writes reusable movie helpers, a data factory, and CRUD tests in classic and operation style.

## Requirements

- **E10-REQ-06 — CRUD helpers:** The suite shall wrap each movie call in a named, typed helper step.
- **E10-REQ-07 — Full journey:** The suite shall create, read, update and delete a movie as an admin.
- **E10-REQ-08 — Read-only user:** The suite shall verify that a `read` user gets 403 on each change.
- **E10-REQ-09 — Users on the fly:** The suite shall run one journey with users created inside the test and auth disabled.
- **E10-REQ-10 — Operation style:** The suite shall repeat create, read and delete with operation objects.
- **E10-REQ-11 — Timeout:** The suite shall verify that a 1 ms timeout with zero retries fails with a timeout error.

## Invariants & Boundaries

- Binding invariants: `INV-2` (hand-written code), `INV-4` (one owner per file), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E10-REQ-06 | Add movie | Step in the log | Hand-written Playwright test |
| E10-REQ-07 | Random movie | Every status and body checked | Hand-written Playwright test |
| E10-REQ-08 | Three calls | 403 each | Hand-written Playwright test |
| E10-REQ-09 | Two new users | Journey passes | Hand-written Playwright test |
| E10-REQ-10 | Three operations | Typed responses | Hand-written Playwright test |
| E10-REQ-11 | 1 ms | Timeout error | Hand-written Playwright test |

Verify: The CRUD tests pass in parallel and leave no movies behind.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-e2e-tests/epic-e2e-tests.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../playwright-utils/playwright/tests
- code — ../playwright-utils/playwright/support

## Notes

- Murat writes the Java. An agent may explain, review or point to the TypeScript source when asked.
- TypeScript references: `crud-movie-eph-users.spec.ts`, `api-request-operation.spec.ts`, `crud-helper-fixture.ts`.

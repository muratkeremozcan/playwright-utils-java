---
id: 1
type: story
title: "A test signs in and calls the API"
parent: epic-e2e-tests
covers: [E10-REQ-01, E10-REQ-02, E10-REQ-03, E10-REQ-04, E10-REQ-05]
invariants: [INV-2, INV-4, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: ["9.2", "2.1", "3.1", "6.2"]
refined: true
hitl: true
risk: medium
---

# A test signs in and calls the API

## Description

Murat writes the suite setup: his composed annotation, the auth provider for the sample backend, and the token tests.

## Requirements

- **E10-REQ-01 — Composed annotation:** The suite shall enable all needed library extensions through one annotation.
- **E10-REQ-02 — Heartbeat:** The suite shall verify the backend heartbeat through the request utility.
- **E10-REQ-03 — Vanilla contrast:** The suite shall fetch a fake token once with plain Playwright and once with the library.
- **E10-REQ-04 — Identity flow:** The suite shall obtain an identity token, validate it and renew it.
- **E10-REQ-05 — Token reuse:** The suite shall prove that two tests receive the same stored token.

## Invariants & Boundaries

- Binding invariants: `INV-2` (hand-written code), `INV-4` (one owner per file), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E10-REQ-01 | Annotated class | All parameters injected | Hand-written Playwright test |
| E10-REQ-02 | `GET /` | 200 | Hand-written Playwright test |
| E10-REQ-03 | Two tests | Same assertions pass | Hand-written Playwright test |
| E10-REQ-04 | `admin` user | Same identity after renewal | Hand-written Playwright test |
| E10-REQ-05 | Two tests | Equal tokens | Hand-written Playwright test |

Verify: `make test-e2e` passes twice in a row, and the second run performs no login.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-e2e-tests/epic-e2e-tests.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../playwright-utils/playwright/tests
- code — ../playwright-utils/playwright/support

## Notes

- Murat writes the Java. An agent may explain, review or point to the TypeScript source when asked.
- TypeScript references: `get-token.spec.ts`, `auth-session-sanity.spec.ts`, `merged-fixtures.ts`, `custom-auth-provider.ts`.

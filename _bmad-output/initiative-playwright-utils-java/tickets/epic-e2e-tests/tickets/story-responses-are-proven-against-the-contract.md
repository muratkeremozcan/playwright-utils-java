---
id: 3
type: story
title: "Responses are proven against the contract"
parent: epic-e2e-tests
covers: [E10-REQ-12, E10-REQ-13, E10-REQ-14, E10-REQ-15]
invariants: [INV-2, INV-4, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: [1, "4.2"]
refined: true
hitl: true
risk: low
---

# Responses are proven against the contract

## Description

Murat writes schema tests against the backend's own OpenAPI document and a hand-made JSON Schema.

## Requirements

- **E10-REQ-12 — JSON Schema:** The suite shall validate a created movie against a JSON Schema and an expected shape.
- **E10-REQ-13 — OpenAPI:** The suite shall validate movie responses against the backend's OpenAPI document in strict mode.
- **E10-REQ-14 — Failure detail:** The suite shall verify that a wrong schema reports path, expected and actual values.
- **E10-REQ-15 — Return mode:** The suite shall verify that return mode reports a failure without throwing.

## Invariants & Boundaries

- Binding invariants: `INV-2` (hand-written code), `INV-4` (one owner per file), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E10-REQ-12 | New movie | Passes | Hand-written Playwright test |
| E10-REQ-13 | 200 and 404 | Both pass | Hand-written Playwright test |
| E10-REQ-14 | Wrong type | All three asserted | Hand-written Playwright test |
| E10-REQ-15 | Wrong schema | `success` is false | Hand-written Playwright test |

Verify: Changing a field's type in the backend makes a schema test fail with that field's path.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-e2e-tests/epic-e2e-tests.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../playwright-utils/playwright/tests
- code — ../playwright-utils/playwright/support

## Notes

- Murat writes the Java. An agent may explain, review or point to the TypeScript source when asked.
- TypeScript references: the specs in `playwright/tests/schema-validation`, without the Zod cases.

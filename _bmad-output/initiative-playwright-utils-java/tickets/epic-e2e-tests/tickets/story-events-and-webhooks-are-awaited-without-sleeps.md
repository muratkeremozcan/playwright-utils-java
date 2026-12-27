---
id: 4
type: story
title: "Events and webhooks are awaited without sleeps"
parent: epic-e2e-tests
covers: [E10-REQ-16, E10-REQ-17, E10-REQ-18, E10-REQ-19, E10-REQ-20, E10-REQ-21]
invariants: [INV-2, INV-4, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: [2, "5.2", "9.3"]
refined: true
hitl: true
risk: medium
---

# Events and webhooks are awaited without sleeps

## Description

Murat writes tests that change a movie and wait for its event-log line and its webhook.

## Requirements

- **E10-REQ-16 — Event polling:** The suite shall poll the event log until each movie change appears.
- **E10-REQ-17 — Webhook per change:** The suite shall await the webhook for a created, updated and deleted movie.
- **E10-REQ-18 — All matchers:** The suite shall use field, partial and predicate matchers at least once each.
- **E10-REQ-19 — Several webhooks:** The suite shall await two webhooks with one call.
- **E10-REQ-20 — Timeout message:** The suite shall verify the timeout error names the template and its matchers.
- **E10-REQ-21 — Parallel safety:** The suite shall use matched-only cleanup so parallel tests keep their webhooks.

## Invariants & Boundaries

- Binding invariants: `INV-2` (hand-written code), `INV-4` (one owner per file), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E10-REQ-16 | Create, update, delete | Three events | Hand-written Playwright test |
| E10-REQ-17 | Three changes | Matching payloads | Hand-written Playwright test |
| E10-REQ-18 | Three templates | All match | Hand-written Playwright test |
| E10-REQ-19 | Two movies | Two payloads | Hand-written Playwright test |
| E10-REQ-20 | Impossible matcher | Both in message | Hand-written Playwright test |
| E10-REQ-21 | Parallel run | No cross-test loss | Hand-written Playwright test |

Verify: The event and webhook tests pass in parallel with no fixed sleep in the code.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-e2e-tests/epic-e2e-tests.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../playwright-utils/playwright/tests
- code — ../playwright-utils/playwright/support

## Notes

- Murat writes the Java. An agent may explain, review or point to the TypeScript source when asked.
- TypeScript references: `crud-movie-event.spec.ts`, `webhook-e2e.spec.ts`.

---
id: 3
type: story
title: "Webhook tests run on MockServer and Mockoon"
parent: epic-async-outcomes
covers: [E05-REQ-23, E05-REQ-24, E05-REQ-25, E05-REQ-26, E05-REQ-27]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: [2]
refined: true
hitl: false
risk: low
---

# Webhook tests run on MockServer and Mockoon

## Description

A test author switches the webhook backend by changing the provider, with tests unchanged.

## Requirements

- **E05-REQ-23 — MockServer:** The MockServer provider shall read received webhooks from MockServer's retrieve endpoint.
- **E05-REQ-24 — Mockoon:** The Mockoon provider shall read received webhooks from Mockoon's admin log.
- **E05-REQ-25 — Client-side filters:** Both providers shall filter by time, method and URL pattern.
- **E05-REQ-26 — No delete by id:** WHEN asked to delete one webhook, both providers shall complete without an error.
- **E05-REQ-27 — Log reset:** WHEN asked to reset, both providers shall clear received requests and keep configured stubs.

## Invariants & Boundaries

- Binding invariants: `INV-1` (api only), `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-5` (parallel safety), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E05-REQ-23 | Webhook sent to MockServer | Returned by the registry | JUnit with containers |
| E05-REQ-24 | Webhook sent to Mockoon | Returned by the registry | JUnit with containers |
| E05-REQ-25 | Each filter | Only matches returned | JUnit against a local stub server |
| E05-REQ-26 | Matched-only cleanup | No error, entry remains | JUnit against a local stub server |
| E05-REQ-27 | Reset with a stub | Log empty, stub works | JUnit with containers |

Verify: The same registry test passes against a MockServer container and a Mockoon container.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-async-outcomes/epic-async-outcomes.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/recurse.md
- docs — ../playwright-utils/docs/webhook.md
- code — ../playwright-utils/src/recurse/recurse.ts, src/webhook

## Notes

- Docker is needed for the container checks. Tag them so `make test` runs without Docker.

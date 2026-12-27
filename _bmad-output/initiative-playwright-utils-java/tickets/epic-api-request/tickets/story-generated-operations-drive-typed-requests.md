---
id: 2
type: story
title: "Generated operations drive typed requests"
parent: epic-api-request
covers: [E03-REQ-14, E03-REQ-15, E03-REQ-16, E03-REQ-17, E03-REQ-18, E03-REQ-19]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: [1]
refined: true
hitl: false
risk: low
---

# Generated operations drive typed requests

## Description

A test author passes an operation object from a code generator, and path, method, body, query and response types follow from it.

## Requirements

- **E03-REQ-14 — Operation call:** WHEN a caller passes an operation, the request utility shall take path, method and response type from it.
- **E03-REQ-15 — Typed inputs:** The operation contract shall reject a body or query of the wrong type at compile time.
- **E03-REQ-16 — Query serialization:** The request utility shall serialize nested query values in bracket notation.
- **E03-REQ-17 — Empty query values:** The request utility shall omit null query values.
- **E03-REQ-18 — Raw parameters:** IF raw parameters and the typed query share a key, THEN the request utility shall send the raw parameter.
- **E03-REQ-19 — Shared options:** The request utility shall apply retry, timeout and headers to operation calls.

## Invariants & Boundaries

- Binding invariants: `INV-1` (api only), `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-5` (parallel safety), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E03-REQ-14 | Create operation | Typed response | JUnit against a local stub server |
| E03-REQ-15 | Wrong body type | Compilation fails | JUnit |
| E03-REQ-16 | `filter.tags=[a,b]` | `filter[tags][0]=a&filter[tags][1]=b` | JUnit |
| E03-REQ-17 | One null field | Field absent | JUnit |
| E03-REQ-18 | Same key twice | Raw value sent | JUnit against a local stub server |
| E03-REQ-19 | Operation with a timeout | Same behavior as 3.1 | JUnit against a local stub server |

Verify: An operation with a nested query object sends the expected query string and returns the operation's response type.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-api-request/epic-api-request.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/api-request.md
- code — ../playwright-utils/src/api-request/api-request.ts

---
id: 1
type: story
title: "Tests send typed requests with automatic retry"
parent: epic-api-request
covers: [E03-REQ-01, E03-REQ-02, E03-REQ-03, E03-REQ-04, E03-REQ-05, E03-REQ-06, E03-REQ-07, E03-REQ-08, E03-REQ-09, E03-REQ-10, E03-REQ-11, E03-REQ-12, E03-REQ-13]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: ["1.1"]
refined: true
hitl: false
risk: medium
---

# Tests send typed requests with automatic retry

## Description

A test author sends any HTTP method and receives a typed response, with transient server errors retried by default.

## Requirements

- **E03-REQ-01 — Methods:** The request utility shall support GET, POST, PUT, PATCH, DELETE and HEAD.
- **E03-REQ-02 — Typed body:** WHEN a caller names a response type, the request utility shall return the status and body as that type.
- **E03-REQ-03 — URL resolution:** The request utility shall prefer the explicit base URL, then the configured base URL, then the raw path.
- **E03-REQ-04 — Slash handling:** The request utility shall join base URL and path with exactly one slash.
- **E03-REQ-05 — Body parsing:** The request utility shall parse JSON as JSON and `text/*` as text.
- **E03-REQ-06 — Unreadable body:** IF a response is neither JSON nor text, or fails to parse, THEN the request utility shall return a null body.
- **E03-REQ-07 — Default retry:** IF a response is 500, 502, 503 or 504, THEN the request utility shall retry up to three times with exponential backoff.
- **E03-REQ-08 — Client errors:** IF a response is 4xx, THEN the request utility shall return it without a retry.
- **E03-REQ-09 — Retries exhausted:** IF the last retry still returns a retryable status, THEN the request utility shall return that response.
- **E03-REQ-10 — Connection failure:** IF the connection fails on every attempt, THEN the request utility shall throw `ApiNetworkException` with the original cause.
- **E03-REQ-11 — Retry control:** WHERE retries are set to zero, the request utility shall send the request once.
- **E03-REQ-12 — Timeout:** WHEN a call sets a timeout, the request utility shall apply it to that request.
- **E03-REQ-13 — Injected parameter:** WHERE a test class registers the extension, JUnit shall inject a ready request utility.

## Invariants & Boundaries

- Binding invariants: `INV-1` (api only), `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-5` (parallel safety), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E03-REQ-01 | Each method | Stub records the method | JUnit against a local stub server |
| E03-REQ-02 | JSON body, record type | Populated record | JUnit against a local stub server |
| E03-REQ-03 | All three cases | Expected URL each time | JUnit against a local stub server |
| E03-REQ-04 | Four slash combinations | Same URL | JUnit |
| E03-REQ-05 | Both content types | Object; string | JUnit against a local stub server |
| E03-REQ-06 | Broken JSON | Status kept, null body, warning | JUnit against a local stub server |
| E03-REQ-07 | 503, 503, 200 | 200 after three calls | JUnit against a local stub server |
| E03-REQ-08 | 404 | One call | JUnit against a local stub server |
| E03-REQ-09 | 503 four times | 503 returned | JUnit against a local stub server |
| E03-REQ-10 | Closed port | Exception with cause | JUnit against a local stub server |
| E03-REQ-11 | 500, zero retries | One call, 500 | JUnit against a local stub server |
| E03-REQ-12 | 1 ms timeout, slow stub | Timeout error | JUnit against a local stub server |
| E03-REQ-13 | Test with an `ApiRequest` parameter | Request succeeds | JUnit against a local stub server |

Verify: Against a stub that returns 503 twice and then 200, one call returns 200 with a typed body.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-api-request/epic-api-request.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/api-request.md
- code — ../playwright-utils/src/api-request/api-request.ts

## Notes

- The TypeScript code returns the last 5xx response when retries run out. Keep that behavior so error tests can assert on it.

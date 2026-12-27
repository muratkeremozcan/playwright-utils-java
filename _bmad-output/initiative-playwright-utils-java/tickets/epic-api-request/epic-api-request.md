---
type: epic
title: "Tests call APIs in one typed line"
parent: initiative-playwright-utils-java
covers: [CAP-3]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
sources: []
companions: [_bmad-output/initiative-playwright-utils-java/contracts.md]
refined: true
risk: medium
---

# Tests call APIs in one typed line

## Description

The `apiRequest` utility: typed calls, URL resolution, Cypress-style retry, and operation objects for generated clients.

## Outcome

A test author sends a request and gets a status and typed body from one fluent call.

## Invariants

- **INV-1 — API only:** The library shall reference no Playwright `Page`, `BrowserContext` or `Browser` type.
- **INV-2 — Hand-written code:** Agents shall write no Java in `sample-app/backend` or `playwright-tests`.
- **INV-3 — Independent lanes:** Library checks shall pass without the sample backend running.
- **INV-4 — One owner per file:** Each story shall edit only the files that contracts.md assigns to it.
- **INV-5 — Parallel safety:** The library shall behave correctly when JUnit runs tests in parallel.
- **INV-6 — Quality gate:** Every story shall end with `make precommit` passing.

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
- **E03-REQ-14 — Operation call:** WHEN a caller passes an operation, the request utility shall take path, method and response type from it.
- **E03-REQ-15 — Typed inputs:** The operation contract shall reject a body or query of the wrong type at compile time.
- **E03-REQ-16 — Query serialization:** The request utility shall serialize nested query values in bracket notation.
- **E03-REQ-17 — Empty query values:** The request utility shall omit null query values.
- **E03-REQ-18 — Raw parameters:** IF raw parameters and the typed query share a key, THEN the request utility shall send the raw parameter.
- **E03-REQ-19 — Shared options:** The request utility shall apply retry, timeout and headers to operation calls.

## Story Coverage Matrix

| Story | Outcome | Requirements Covered |
| --- | --- | --- |
| **3.1** | Tests send typed requests with automatic retry | E03-REQ-01 to E03-REQ-13 |
| **3.2** | Generated operations drive typed requests | E03-REQ-14 to E03-REQ-19 |

## Done when

- Every non-UI parameter in the TypeScript `apiRequest` has a Java counterpart.
- The same utility works as a plain object and as an injected JUnit parameter.

## Boundaries

- Non-goal: UI mode (`API_E2E_UI_MODE`), which draws cards on a browser page.
- Touch point: `validateSchema` on the response — added by the schema epic; owner: epic-schema-validation.

## References

- parent — _bmad-output/initiative-playwright-utils-java/initiative-playwright-utils-java.md, section Capabilities
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/api-request.md
- code — ../playwright-utils/src/api-request/api-request.ts

## Notes

- Decision: 2026-12-27 — calls are synchronous, because Playwright Java is synchronous.

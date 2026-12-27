---
type: epic
title: "Tests reuse logins safely"
parent: initiative-playwright-utils-java
covers: [CAP-6]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
sources: []
companions: [_bmad-output/initiative-playwright-utils-java/contracts.md]
refined: true
risk: high
---

# Tests reuse logins safely

## Description

The auth-session utility: a provider interface, tokens stored per environment and user, and JUnit injection.

## Outcome

A test author asks for a token by user and logs in once per user, even with parallel tests.

## Invariants

- **INV-1 — API only:** The library shall reference no Playwright `Page`, `BrowserContext` or `Browser` type.
- **INV-2 — Hand-written code:** Agents shall write no Java in `sample-app/backend` or `playwright-tests`.
- **INV-3 — Independent lanes:** Library checks shall pass without the sample backend running.
- **INV-4 — One owner per file:** Each story shall edit only the files that contracts.md assigns to it.
- **INV-5 — Parallel safety:** The library shall behave correctly when JUnit runs tests in parallel.
- **INV-6 — Quality gate:** Every story shall end with `make precommit` passing.

## Requirements

- **E06-REQ-01 — Provider contract:** The library shall obtain environment, user, token extraction, expiry and login only through the provider interface.
- **E06-REQ-02 — Provider missing:** IF no provider is configured, THEN the library shall fail with a message naming the setup call.
- **E06-REQ-03 — Storage layout:** The library shall store each token under `.auth/<environment>/<user>/storage-state.json` by default.
- **E06-REQ-04 — Reuse:** WHILE a stored token is valid, the library shall return it without calling login.
- **E06-REQ-05 — Renewal:** IF a stored token is expired or unreadable, THEN the library shall log in again and replace the file.
- **E06-REQ-06 — Single login:** WHEN parallel tests request the same missing token, the library shall log in once.
- **E06-REQ-07 — Safe writes:** IF another process holds the token file, THEN the library shall wait for it before reading or writing.
- **E06-REQ-08 — Clear:** WHEN a caller clears a token, the library shall delete only that environment and user's token.
- **E06-REQ-09 — Token parameter:** WHERE a test class registers the extension, JUnit shall inject the default user's token into an annotated parameter.
- **E06-REQ-10 — Named user:** WHERE a class or method names a user, JUnit shall inject that user's token.
- **E06-REQ-11 — Two users:** WHEN one test asks for two users, JUnit shall inject both tokens.
- **E06-REQ-12 — Auth disabled:** WHERE auth is disabled for a test, JUnit shall inject an empty token without a login.
- **E06-REQ-13 — Environment:** The extension shall read the environment from `TEST_ENV` and default to `local`.
- **E06-REQ-14 — Login failure:** IF the provider's login fails, THEN the extension shall fail the test with the environment and user.

## Story Coverage Matrix

| Story | Outcome | Requirements Covered |
| --- | --- | --- |
| **6.1** | Tokens are stored and reused per user | E06-REQ-01 to E06-REQ-08 |
| **6.2** | Tests receive a token for the user they name | E06-REQ-09 to E06-REQ-14 |

## Done when

- One login per environment and user across a parallel run.
- A second run reuses unexpired tokens from disk.

## Boundaries

- Non-goal: applying sessions to a browser context or page.
- Touch point: the auth provider implementation — written by hand for the sample app; owner: epic-e2e-tests.

## References

- parent — _bmad-output/initiative-playwright-utils-java/initiative-playwright-utils-java.md, section Capabilities
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/auth-session.md
- code — ../playwright-utils/src/auth-session

## Notes

- Decision: 2026-12-27 — token files keep Playwright's storage-state JSON, so `APIRequestContext` can load them and they stay interchangeable with the TypeScript library.

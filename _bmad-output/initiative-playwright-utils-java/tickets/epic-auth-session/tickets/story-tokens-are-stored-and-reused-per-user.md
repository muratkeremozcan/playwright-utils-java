---
id: 1
type: story
title: "Tokens are stored and reused per user"
parent: epic-auth-session
covers: [E06-REQ-01, E06-REQ-02, E06-REQ-03, E06-REQ-04, E06-REQ-05, E06-REQ-06, E06-REQ-07, E06-REQ-08]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: ["1.1"]
refined: true
hitl: false
risk: high
---

# Tokens are stored and reused per user

## Description

A test author plugs in an auth provider, and the library stores, reuses and renews its tokens on disk.

## Requirements

- **E06-REQ-01 — Provider contract:** The library shall obtain environment, user, token extraction, expiry and login only through the provider interface.
- **E06-REQ-02 — Provider missing:** IF no provider is configured, THEN the library shall fail with a message naming the setup call.
- **E06-REQ-03 — Storage layout:** The library shall store each token under `.auth/<environment>/<user>/storage-state.json` by default.
- **E06-REQ-04 — Reuse:** WHILE a stored token is valid, the library shall return it without calling login.
- **E06-REQ-05 — Renewal:** IF a stored token is expired or unreadable, THEN the library shall log in again and replace the file.
- **E06-REQ-06 — Single login:** WHEN parallel tests request the same missing token, the library shall log in once.
- **E06-REQ-07 — Safe writes:** IF another process holds the token file, THEN the library shall wait for it before reading or writing.
- **E06-REQ-08 — Clear:** WHEN a caller clears a token, the library shall delete only that environment and user's token.

## Invariants & Boundaries

- Binding invariants: `INV-1` (api only), `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-5` (parallel safety), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E06-REQ-01 | Stub provider | All calls observed | JUnit |
| E06-REQ-02 | No provider | Named in message | JUnit |
| E06-REQ-03 | Two users | Two files | JUnit |
| E06-REQ-04 | Second request | Zero logins | JUnit |
| E06-REQ-05 | Expired; corrupt file | One login each | JUnit |
| E06-REQ-06 | 20 threads | One login | JUnit |
| E06-REQ-07 | Two processes | Valid JSON, no loss | JUnit |
| E06-REQ-08 | Two users, clear one | Other remains | JUnit |

Verify: Twenty parallel requests for the same user trigger one login and return the same token.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-auth-session/epic-auth-session.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/auth-session.md
- code — ../playwright-utils/src/auth-session

## Notes

- Extra check beyond the criteria: run two JVMs at once against the same storage folder.

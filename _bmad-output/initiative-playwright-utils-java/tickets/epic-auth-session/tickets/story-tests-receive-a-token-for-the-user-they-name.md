---
id: 2
type: story
title: "Tests receive a token for the user they name"
parent: epic-auth-session
covers: [E06-REQ-09, E06-REQ-10, E06-REQ-11, E06-REQ-12, E06-REQ-13, E06-REQ-14]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: [1]
refined: true
hitl: false
risk: medium
---

# Tests receive a token for the user they name

## Description

A test author gets a token as a test parameter, picks another user with an annotation, or turns auth off.

## Requirements

- **E06-REQ-09 — Token parameter:** WHERE a test class registers the extension, JUnit shall inject the default user's token into an annotated parameter.
- **E06-REQ-10 — Named user:** WHERE a class or method names a user, JUnit shall inject that user's token.
- **E06-REQ-11 — Two users:** WHEN one test asks for two users, JUnit shall inject both tokens.
- **E06-REQ-12 — Auth disabled:** WHERE auth is disabled for a test, JUnit shall inject an empty token without a login.
- **E06-REQ-13 — Environment:** The extension shall read the environment from `TEST_ENV` and default to `local`.
- **E06-REQ-14 — Login failure:** IF the provider's login fails, THEN the extension shall fail the test with the environment and user.

## Invariants & Boundaries

- Binding invariants: `INV-1` (api only), `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-5` (parallel safety), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E06-REQ-09 | `@AuthToken String token` | Token value | JUnit |
| E06-REQ-10 | Method overrides class | Method's user | JUnit |
| E06-REQ-11 | Two annotated parameters | Two different tokens | JUnit |
| E06-REQ-12 | Disabled method | Empty token, zero logins | JUnit |
| E06-REQ-13 | Set; unset | Value; `local` | JUnit |
| E06-REQ-14 | Provider throws | Both in message | JUnit |

Verify: One class runs three tests as default user, as `admin` and with auth disabled, and each sees the right token.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-auth-session/epic-auth-session.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/auth-session.md
- code — ../playwright-utils/src/auth-session

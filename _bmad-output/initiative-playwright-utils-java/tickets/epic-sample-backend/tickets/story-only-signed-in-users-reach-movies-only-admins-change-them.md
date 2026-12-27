---
id: 2
type: story
title: "Only signed-in users reach movies, only admins change them"
parent: epic-sample-backend
covers: [E09-REQ-12, E09-REQ-13, E09-REQ-14, E09-REQ-15, E09-REQ-16, E09-REQ-17, E09-REQ-18, E09-REQ-19, E09-REQ-20, E09-REQ-21]
invariants: [INV-2, INV-4, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: [1]
refined: true
hitl: true
risk: medium
---

# Only signed-in users reach movies, only admins change them

## Description

Murat writes the token endpoints and the filters that check identity and role.

## Requirements

- **E09-REQ-12 — Fake token:** WHEN a client posts to `/auth/fake-token`, the backend shall return and set access and refresh tokens.
- **E09-REQ-13 — Identity token:** WHEN a client posts username, password and user identifier, the backend shall issue a token carrying that identity.
- **E09-REQ-14 — Missing credentials:** IF username or password is missing, THEN the backend shall return 400.
- **E09-REQ-15 — Validate:** WHEN a client calls `/auth/validate`, the backend shall report whether its cookie is valid and for whom.
- **E09-REQ-16 — Renew:** WHEN a client posts a valid refresh cookie, the backend shall issue a new access token with the same identity.
- **E09-REQ-17 — Refresh missing:** IF the refresh cookie is missing or malformed, THEN the backend shall return 401.
- **E09-REQ-18 — Logout:** WHEN a client posts to `/auth/logout`, the backend shall expire both cookies.
- **E09-REQ-19 — Token required:** IF a movie request has no valid token from the last hour, THEN the backend shall return 401.
- **E09-REQ-20 — Token sources:** The backend shall accept the token from the `app-jwt` cookie or the `Authorization` header.
- **E09-REQ-21 — Admin only:** IF a user other than `admin` creates, updates or deletes a movie, THEN the backend shall return 403.

## Invariants & Boundaries

- Binding invariants: `INV-2` (hand-written code), `INV-4` (one owner per file), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E09-REQ-12 | Empty post | Body and two cookies | Hand-written Spring test |
| E09-REQ-13 | `admin` user | Identity in token | Hand-written Spring test |
| E09-REQ-14 | No password | 400 | Hand-written Spring test |
| E09-REQ-15 | Valid; none | True with user; false | Hand-written Spring test |
| E09-REQ-16 | Refresh cookie | New token, same user | Hand-written Spring test |
| E09-REQ-17 | No cookie | 401 | Hand-written Spring test |
| E09-REQ-18 | Signed-in client | Cookies expired | Hand-written Spring test |
| E09-REQ-19 | None; two hours old | 401 each | Hand-written Spring test |
| E09-REQ-20 | Each source | 200 each | Hand-written Spring test |
| E09-REQ-21 | `read` user | 403 | Hand-written Spring test |

Verify: Without a token `/movies` returns 401; a `read` user gets 403 on create; an `admin` succeeds.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-sample-backend/epic-sample-backend.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../playwright-utils/sample-app/backend/src
- code — ../playwright-utils/sample-app/shared/types/schema.ts

## Notes

- Murat writes the Java. An agent may explain, review or point to the TypeScript source when asked.
- Practice focus: servlet filters or interceptors, cookies, request-scoped identity.

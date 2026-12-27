---
type: epic
title: "A Java movie API to test against"
parent: initiative-playwright-utils-java
covers: [CAP-9]
invariants: [INV-2, INV-4, INV-6]
sources: []
companions: [_bmad-output/initiative-playwright-utils-java/contracts.md]
refined: true
risk: medium
---

# A Java movie API to test against

## Description

Murat hand-writes the Spring Boot version of the TypeScript sample backend. Agents plan and review here; they write no Java.

## Outcome

Murat practices Spring Boot on a real service, and the library gets a real API to be tested against.

## Invariants

- **INV-2 — Hand-written code:** Agents shall write no Java in `sample-app/backend` or `playwright-tests`.
- **INV-4 — One owner per file:** Each story shall edit only the files that contracts.md assigns to it.
- **INV-6 — Quality gate:** Every story shall end with `make precommit` passing.

## Requirements

- **E09-REQ-01 — Heartbeat:** WHEN a client calls `GET /`, the backend shall return 200 with `Server is running`.
- **E09-REQ-02 — Create:** WHEN a client posts a valid movie, the backend shall store it and return it with a new id.
- **E09-REQ-03 — Validation:** IF a movie has an empty name, empty director or a year outside 1900 to next year, THEN the backend shall return 400.
- **E09-REQ-04 — Duplicate:** IF a movie name already exists, THEN the backend shall return 409.
- **E09-REQ-05 — Read:** The backend shall return all movies, one by id, or one by the `name` query.
- **E09-REQ-06 — Partial update:** WHEN a client puts some fields, the backend shall change only those fields.
- **E09-REQ-07 — Delete:** WHEN a client deletes a movie, the backend shall return `Movie {id} has been deleted`.
- **E09-REQ-08 — Unknown movie:** IF the id does not exist, THEN the backend shall return 404 with `Movie with ID {id} not found`.
- **E09-REQ-09 — Bad id:** IF the id is not a number, THEN the backend shall return 400.
- **E09-REQ-10 — API document:** The backend shall serve an OpenAPI document that describes every movie route and response.
- **E09-REQ-11 — Sample files:** The backend shall serve the sample files under `/files`.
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
- **E09-REQ-22 — Event log:** WHEN a movie is created, updated or deleted, the backend shall append an event with topic, key and movie to a log file.
- **E09-REQ-23 — Webhook:** WHEN a movie changes, the backend shall post an event name, timestamp and movie data to the webhook URL.
- **E09-REQ-24 — Best effort:** IF webhook delivery fails, THEN the backend shall still return the movie response.
- **E09-REQ-25 — Journal:** The backend shall store posts to `/webhooks` and list them at `/__admin/requests` in WireMock format.
- **E09-REQ-26 — Journal filter:** WHEN `since` is given, the journal shall return only later entries.
- **E09-REQ-27 — Journal cleanup:** The journal shall support deleting all entries, one by id, and those matching criteria.
- **E09-REQ-28 — Journal count:** WHEN a client posts to `/__admin/requests/count`, the journal shall return the number of entries.
- **E09-REQ-29 — Publish:** WHILE a broker is reachable, the backend shall publish each movie event to its topic with the movie id as key.
- **E09-REQ-30 — Broker down:** IF no broker is reachable within three seconds, THEN the backend shall complete the request without an error.

## Story Coverage Matrix

| Story | Outcome | Requirements Covered |
| --- | --- | --- |
| **9.1** | Movies can be created, read, updated and deleted | E09-REQ-01 to E09-REQ-11 |
| **9.2** | Only signed-in users reach movies, only admins change them | E09-REQ-12 to E09-REQ-21 |
| **9.3** | Movie changes send events and webhooks | E09-REQ-22 to E09-REQ-28 |
| **9.4** | Movie events reach Kafka when it runs | E09-REQ-29 to E09-REQ-30 |

## Done when

- The backend answers the same routes, statuses and bodies as the TypeScript backend.
- Murat wrote every Java file in the module.

## Boundaries

- Non-goal: the UI sample app.
- Non-goal: production security. Tokens stay fake, as in the TypeScript app.

## References

- parent — _bmad-output/initiative-playwright-utils-java/initiative-playwright-utils-java.md, section Capabilities
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../playwright-utils/sample-app/backend/src
- code — ../playwright-utils/sample-app/shared/types/schema.ts

## Notes

- Decision: 2026-12-27 — Murat writes all Java here for practice. An agent may explain, review and point at the TypeScript source when asked.

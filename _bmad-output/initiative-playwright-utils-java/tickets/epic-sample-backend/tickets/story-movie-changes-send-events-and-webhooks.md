---
id: 3
type: story
title: "Movie changes send events and webhooks"
parent: epic-sample-backend
covers: [E09-REQ-22, E09-REQ-23, E09-REQ-24, E09-REQ-25, E09-REQ-26, E09-REQ-27, E09-REQ-28]
invariants: [INV-2, INV-4, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: [2]
refined: true
hitl: true
risk: low
---

# Movie changes send events and webhooks

## Description

Murat writes the event log, webhook sender and a WireMock-compatible journal for tests to read.

## Requirements

- **E09-REQ-22 — Event log:** WHEN a movie is created, updated or deleted, the backend shall append an event with topic, key and movie to a log file.
- **E09-REQ-23 — Webhook:** WHEN a movie changes, the backend shall post an event name, timestamp and movie data to the webhook URL.
- **E09-REQ-24 — Best effort:** IF webhook delivery fails, THEN the backend shall still return the movie response.
- **E09-REQ-25 — Journal:** The backend shall store posts to `/webhooks` and list them at `/__admin/requests` in WireMock format.
- **E09-REQ-26 — Journal filter:** WHEN `since` is given, the journal shall return only later entries.
- **E09-REQ-27 — Journal cleanup:** The journal shall support deleting all entries, one by id, and those matching criteria.
- **E09-REQ-28 — Journal count:** WHEN a client posts to `/__admin/requests/count`, the journal shall return the number of entries.

## Invariants & Boundaries

- Binding invariants: `INV-2` (hand-written code), `INV-4` (one owner per file), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E09-REQ-22 | Create a movie | `movie-created` line | Hand-written Spring test |
| E09-REQ-23 | Update a movie | `movie.updated` received | Hand-written Spring test |
| E09-REQ-24 | Receiver offline | 200 | Hand-written Spring test |
| E09-REQ-25 | One post | `requests` has one entry | Hand-written Spring test |
| E09-REQ-26 | Timestamp between two | One entry | Hand-written Spring test |
| E09-REQ-27 | Each call | Expected remainder | Hand-written Spring test |
| E09-REQ-28 | Two entries | `count` is 2 | Hand-written Spring test |

Verify: Creating a movie adds one line to the event log and one entry at `/__admin/requests`.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-sample-backend/epic-sample-backend.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../playwright-utils/sample-app/backend/src
- code — ../playwright-utils/sample-app/shared/types/schema.ts

## Notes

- Murat writes the Java. An agent may explain, review or point to the TypeScript source when asked.
- Practice focus: application events, async work, concurrent collections, HTTP client.

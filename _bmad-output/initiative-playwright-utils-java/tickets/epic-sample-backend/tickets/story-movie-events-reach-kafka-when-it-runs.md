---
id: 4
type: story
title: "Movie events reach Kafka when it runs"
parent: epic-sample-backend
covers: [E09-REQ-29, E09-REQ-30]
invariants: [INV-2, INV-4, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: [3]
refined: true
hitl: true
risk: low
---

# Movie events reach Kafka when it runs

## Description

Murat adds a Kafka producer that publishes movie events and stays silent when no broker is up.

## Requirements

- **E09-REQ-29 — Publish:** WHILE a broker is reachable, the backend shall publish each movie event to its topic with the movie id as key.
- **E09-REQ-30 — Broker down:** IF no broker is reachable within three seconds, THEN the backend shall complete the request without an error.

## Invariants & Boundaries

- Binding invariants: `INV-2` (hand-written code), `INV-4` (one owner per file), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E09-REQ-29 | Create a movie | Message on topic | Hand-written Spring test |
| E09-REQ-30 | Broker stopped | 200 | Hand-written Spring test |

Verify: With the Kafka containers up, creating a movie shows a `movie-created` message; with them down, creation still succeeds.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-sample-backend/epic-sample-backend.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../playwright-utils/sample-app/backend/src
- code — ../playwright-utils/sample-app/shared/types/schema.ts

## Notes

- Murat writes the Java. An agent may explain, review or point to the TypeScript source when asked.
- Practice focus: Spring Kafka, timeouts, Testcontainers.
- Optional stretch. Nothing waits on it.

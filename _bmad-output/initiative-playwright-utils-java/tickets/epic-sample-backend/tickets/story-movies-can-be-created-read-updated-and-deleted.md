---
id: 1
type: story
title: "Movies can be created, read, updated and deleted"
parent: epic-sample-backend
covers: [E09-REQ-01, E09-REQ-02, E09-REQ-03, E09-REQ-04, E09-REQ-05, E09-REQ-06, E09-REQ-07, E09-REQ-08, E09-REQ-09, E09-REQ-10, E09-REQ-11]
invariants: [INV-2, INV-4, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: ["1.1"]
refined: true
hitl: true
risk: low
---

# Movies can be created, read, updated and deleted

## Description

Murat writes the movie controller, service, repository port and database adapter, with validation and generated API docs.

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

## Invariants & Boundaries

- Binding invariants: `INV-2` (hand-written code), `INV-4` (one owner per file), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E09-REQ-01 | `GET /` | 200 and message | Hand-written Spring test |
| E09-REQ-02 | Valid body | 200, `data.id` set | Hand-written Spring test |
| E09-REQ-03 | Each bad field | 400 naming the field | Hand-written Spring test |
| E09-REQ-04 | Same name twice | 409 | Hand-written Spring test |
| E09-REQ-05 | Three calls | `status` and `data` | Hand-written Spring test |
| E09-REQ-06 | Rating only | Other fields kept | Hand-written Spring test |
| E09-REQ-07 | Existing id | 200 and message | Hand-written Spring test |
| E09-REQ-08 | Unknown id | 404 and message | Hand-written Spring test |
| E09-REQ-09 | `/movies/abc` | 400 | Hand-written Spring test |
| E09-REQ-10 | `GET /v3/api-docs` | All routes listed | Hand-written Spring test |
| E09-REQ-11 | `GET /files/simple.pdf` | 200, PDF bytes | Hand-written Spring test |

Verify: With `make dev` running, curl creates, reads, updates and deletes a movie on port 3001.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-sample-backend/epic-sample-backend.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../playwright-utils/sample-app/backend/src
- code — ../playwright-utils/sample-app/shared/types/schema.ts

## Notes

- Murat writes the Java. An agent may explain, review or point to the TypeScript source when asked.
- Practice focus: records, constructor injection, ports and adapters, Bean Validation, exception handling.
- Open question: which database? The TypeScript app uses SQLite; H2 needs less setup. Murat picks while building.

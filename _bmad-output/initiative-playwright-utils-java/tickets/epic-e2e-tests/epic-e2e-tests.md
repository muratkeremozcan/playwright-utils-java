---
type: epic
title: "Playwright Java tests prove the library"
parent: initiative-playwright-utils-java
covers: [CAP-10]
invariants: [INV-2, INV-4, INV-6]
sources: []
companions: [_bmad-output/initiative-playwright-utils-java/contracts.md]
refined: true
risk: medium
---

# Playwright Java tests prove the library

## Description

Murat hand-writes the Playwright Java suite that uses the library against the sample backend. Agents plan and review here; they write no Java.

## Outcome

Murat practices Playwright Java, and the library is proven by its first real user.

## Invariants

- **INV-2 — Hand-written code:** Agents shall write no Java in `sample-app/backend` or `playwright-tests`.
- **INV-4 — One owner per file:** Each story shall edit only the files that contracts.md assigns to it.
- **INV-6 — Quality gate:** Every story shall end with `make precommit` passing.

## Requirements

- **E10-REQ-01 — Composed annotation:** The suite shall enable all needed library extensions through one annotation.
- **E10-REQ-02 — Heartbeat:** The suite shall verify the backend heartbeat through the request utility.
- **E10-REQ-03 — Vanilla contrast:** The suite shall fetch a fake token once with plain Playwright and once with the library.
- **E10-REQ-04 — Identity flow:** The suite shall obtain an identity token, validate it and renew it.
- **E10-REQ-05 — Token reuse:** The suite shall prove that two tests receive the same stored token.
- **E10-REQ-06 — CRUD helpers:** The suite shall wrap each movie call in a named, typed helper step.
- **E10-REQ-07 — Full journey:** The suite shall create, read, update and delete a movie as an admin.
- **E10-REQ-08 — Read-only user:** The suite shall verify that a `read` user gets 403 on each change.
- **E10-REQ-09 — Users on the fly:** The suite shall run one journey with users created inside the test and auth disabled.
- **E10-REQ-10 — Operation style:** The suite shall repeat create, read and delete with operation objects.
- **E10-REQ-11 — Timeout:** The suite shall verify that a 1 ms timeout with zero retries fails with a timeout error.
- **E10-REQ-12 — JSON Schema:** The suite shall validate a created movie against a JSON Schema and an expected shape.
- **E10-REQ-13 — OpenAPI:** The suite shall validate movie responses against the backend's OpenAPI document in strict mode.
- **E10-REQ-14 — Failure detail:** The suite shall verify that a wrong schema reports path, expected and actual values.
- **E10-REQ-15 — Return mode:** The suite shall verify that return mode reports a failure without throwing.
- **E10-REQ-16 — Event polling:** The suite shall poll the event log until each movie change appears.
- **E10-REQ-17 — Webhook per change:** The suite shall await the webhook for a created, updated and deleted movie.
- **E10-REQ-18 — All matchers:** The suite shall use field, partial and predicate matchers at least once each.
- **E10-REQ-19 — Several webhooks:** The suite shall await two webhooks with one call.
- **E10-REQ-20 — Timeout message:** The suite shall verify the timeout error names the template and its matchers.
- **E10-REQ-21 — Parallel safety:** The suite shall use matched-only cleanup so parallel tests keep their webhooks.
- **E10-REQ-22 — Four formats:** The suite shall download and assert on one CSV, Excel, PDF and ZIP file.
- **E10-REQ-23 — CSV inside ZIP:** The suite shall extract a CSV from the ZIP and read it from bytes.

## Story Coverage Matrix

| Story | Outcome | Requirements Covered |
| --- | --- | --- |
| **10.1** | A test signs in and calls the API | E10-REQ-01 to E10-REQ-05 |
| **10.2** | Movie CRUD is covered for every role | E10-REQ-06 to E10-REQ-11 |
| **10.3** | Responses are proven against the contract | E10-REQ-12 to E10-REQ-15 |
| **10.4** | Events and webhooks are awaited without sleeps | E10-REQ-16 to E10-REQ-21 |
| **10.5** | Exported files are checked over the API | E10-REQ-22 to E10-REQ-23 |

## Done when

- The in-scope TypeScript API scenarios pass in Java against the Java backend.
- The suite passes in parallel, three times in a row.
- Murat wrote every Java file in the module.

## Boundaries

- Non-goal: browser tests.
- Non-goal: the library's own unit tests, which ship with each library story.

## References

- parent — _bmad-output/initiative-playwright-utils-java/initiative-playwright-utils-java.md, section Capabilities
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- code — ../playwright-utils/playwright/tests
- code — ../playwright-utils/playwright/support

## Notes

- Decision: 2026-12-27 — Murat writes all Java here for practice. Friction he hits becomes a library ticket.
- Murat composes his own annotation from the library's extensions. This is the Java counterpart of `mergeTests` and part of the practice.

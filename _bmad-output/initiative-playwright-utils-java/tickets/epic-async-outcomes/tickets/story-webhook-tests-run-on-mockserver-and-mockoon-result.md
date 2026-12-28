---
title: "Webhook tests run on MockServer and Mockoon"
ticket: 3
status: built
interactive: false
review: "none"
baseline_revision: "8deabf231786760088857aee73693b0e4d3e41b7"
---

# Result: webhook tests run on MockServer and Mockoon

## Verification & AC Proof

Paths are relative to `playwright-utils/src/main/java/io/github/muratkeremozcan/playwrightutils/webhook/`. "Containers" is `WebhookContainersTest`, run with `./gradlew :playwright-utils:dockerTest`: 28 passed. It holds one set of seven tests and runs it against MockServer 9.4.1 and 5.15.0 and Mockoon 9.12.0 and 9.5.0. "Recorded" is `LogProvidersTest`, which serves logs recorded from those four servers through WireMock. `make precommit` ran 728 library tests, 93 of them in `webhook`, with no failure.

| ID | Implementation | Executed test or command | Observed result |
| --- | --- | --- | --- |
| E05-REQ-23 | `MockServerWebhookProvider.java:49` | Containers `returnsTheNewWebhookAndIgnoresTheOlderOne`, `listsBrokenJsonNextToOtherWebhooks` on both MockServer versions | The registry returned the typed webhook, ignored an identical older one, and showed broken JSON as raw text |
| E05-REQ-24 | `MockoonWebhookProvider.java:44` | The same tests on both Mockoon versions; Recorded `leavesOutCallbacksAndAdminRequestsOfMockoon`, `explainsRejectedMockoonToken` | Same result; callbacks and admin calls left out; a rejected token is explained |
| E05-REQ-25 | `MockServerWebhookProvider.java:49`, `MockoonWebhookProvider.java:44` | Recorded `returnsOnlyWhatPassesTheFilter`; Containers `filtersByTimeMethodAndUrl` | Each filter returned only its matches |
| E05-REQ-26 | `MockServerWebhookProvider.java:65`, `MockoonWebhookProvider.java:57` | Recorded and Containers `leavesTheEntryAfterMatchedOnlyCleanup` | No error, and the entry remained |
| E05-REQ-27 | `MockServerWebhookProvider.java:71`, `MockoonWebhookProvider.java:63` | Containers `resetEmptiesTheLogAndKeepsTheStub` | Log empty, stub still answered 201 |
| Stable ids | `WebhookIds.java` | `WebhookIdsTest`; Containers `givesSimultaneousIdenticalWebhooksStableIds`, `keepsIdsWhenTheLogOverflows` | Ids unique and unchanged after new entries and after the server dropped old ones |
| INV-1 | Whole package | PMD rule `ApiOnly` in `make precommit` | No violation |
| INV-2 | Files in `playwright-utils` only | `git status` | No Java in the two hand-written modules |
| INV-3 | `webhook` tests | `make precommit` with no backend started; `make test` with `DOCKER_HOST` set to a closed port | Exit 0 |
| INV-4 | Package `webhook`, `docs/webhook.md`, tests and their resources | `git status` | No other source file changed |
| INV-5 | Each provider instance keeps its own state | Containers `givesSimultaneousIdenticalWebhooksStableIds` | 12 webhooks sent in parallel were all listed with distinct ids |
| INV-6 | All modules | `make fix`, `make precommit` | Exit 0 |

Six faults were put into the code one at a time: no handling of dropped entries, no position in the id, MockServer's JSON format, no client-side filter, no exclusion of callbacks and admin calls, and no log limit parameter. At least three tests failed for each.

The two new Java examples in `docs/webhook.md` were compiled against the library.

## Rulings

- Ruling: current versions of both servers do supply an id: `correlationId` in MockServer's `LOG_ENTRIES` format and `uuid` in Mockoon 9.6.1 and later. The providers use it, because it stays stable in every case. For older versions they derive an id from time, content hash and position. Cost if wrong: remove two fields, and derived ids take over.
- Ruling: a derived position needs memory once the server drops one of several identical entries, so a provider instance remembers how many it saw. One case stays open: an identical webhook of the same millisecond arrives while another is dropped, both between two reads. Cost if wrong: one missed webhook in that case.
- Ruling: the MockServer provider retrieves `REQUESTS` as `LOG_ENTRIES`. TypeScript uses `REQUEST_RESPONSES` as `JSON`. MockServer 9.4.1 answers that with 400 for the whole log when one body is broken JSON, and it has no ids. Cost if wrong: a few lines.
- Ruling: `MockoonWebhookProvider` takes an admin token, because Mockoon 9.7.0 and later answer 401 without one. Null is for older versions. Cost if wrong: one constructor parameter.
- Ruling: `delete` does nothing and logs nothing. TypeScript warns at each call, which would add a warning per webhook to every matched-only test. Cost if wrong: one log line.
- Ruling: `url()` holds the path and the query for both servers, so URL patterns can match query parameters. Cost if wrong: a few lines.
- Ruling: MockServer 5.15.0 logs a time without a zone. The provider reads it as UTC, the zone of the Docker image. The registry compares only times of the same server, so an offset does not affect waiting. Cost if wrong: `receivedAt()` is off by the zone offset.

## Review


Medium review by one independent reviewer. One finding, fixed: the MockServer URL encoded `: / , @`, so a URL pattern that worked on another server missed.

Codex Security: skipped at Murat's request.

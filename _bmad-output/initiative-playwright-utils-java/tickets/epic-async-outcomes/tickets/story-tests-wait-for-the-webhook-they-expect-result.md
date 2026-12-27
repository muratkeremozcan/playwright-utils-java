---
title: "Tests wait for the webhook they expect"
ticket: 2
status: built
interactive: false
review: "none"
baseline_revision: "1a8f844233832c15c857c44bd13193dcc5fd475b"
---

# Result: tests wait for the webhook they expect

## Verification & AC Proof

Paths are relative to `playwright-utils/src/main/java/io/github/muratkeremozcan/playwrightutils/webhook/`. Tests ran with `./gradlew :playwright-utils:test --tests '*webhook*'`: 71 passed. "Template", "Registry", "Provider" and "Extension" stand for `WebhookTemplateTest`, `WebhookRegistryTest`, `WireMockWebhookProviderTest` and `WebhookExtensionTest`. Provider and Extension run against a real local WireMock server.

| ID | Implementation | Executed test or command | Observed result |
| --- | --- | --- | --- |
| E05-REQ-11 | `WebhookTemplate.java:90` | Template `matchesOnlyWhenEveryMatcherPasses` | Full match accepted, each single mismatch rejected |
| E05-REQ-12 | `Payloads.java:90` | Template `requiresArraysOfEqualLengthInPartialMatch` | `[1,2]` against `[1,2,3]` is no match, and the reverse too |
| E05-REQ-13 | `WebhookTemplate.java:201` | Template `keepsCopyAndOriginalApart` | Matchers and timeout of both builders stay apart |
| E05-REQ-14 | `WebhookRegistry.java:55` | Provider `returnsTypedPayloadOfDelayedWebhook` | Webhook sent after 100 ms returned as a typed record |
| E05-REQ-15 | `WebhookRegistry.java:66` | Provider `returnsExactlyTheRequestedNumber` | Three arrived, two returned |
| E05-REQ-16 | `WebhookRegistry.java:88` | Provider `ignoresMatchingWebhookFromBeforeTheRegistry`; Registry `returnsNewWebhookThatSharesItsMillisecondWithAnOlderOne`, `neverReturnsAnOlderWebhookOfTheSameMillisecond`, `worksWhenTheJournalClockIsYearsBehindOrAhead` | Older webhook ignored, new one of the same millisecond returned |
| E05-REQ-17 | `WebhookTimeoutException.java:64` | Provider `listsTheLastTenOfTwelveWhenNothingMatches` | Ten listed, total 12, matcher in the message |
| E05-REQ-18 | `WebhookTimeoutException.java:92` | Provider `showsPlainTextBody`; Registry `showsRawTextOfBodiesThatAreNotJson` | Raw text in the message |
| E05-REQ-19 | `WebhookRegistry.java:103` | Provider `leavesTheWebhooksOfOtherTests`; Extension `keepsParallelTestsApartWithMatchedOnlyCleanup` | The other test's entry remains |
| E05-REQ-20 | `WebhookRegistry.java:103` | Extension `injectsRegistryBackedByTheNamedProviderAndEmptiesTheJournal` | Journal empty after the test |
| E05-REQ-21 | `WebhookExtension.java:94` | Extension `keepsTheResultWhenTheJournalIsOfflineAtCleanup` | Test passed, one warning logged |
| E05-REQ-22 | `WebhookExtension.java:57` | Extension `injectsRegistryBackedByTheNamedProviderAndEmptiesTheJournal`, `explainsMissingProvider` | Registry injected; without a factory the error names `@WebhookTest(provider =` |
| INV-1 | Whole package | PMD rule `ApiOnly` in `make precommit` | No violation |
| INV-2 | Files in `playwright-utils` only | `git status` | No Java in the two hand-written modules |
| INV-3 | `webhook` tests | `make precommit` with no backend started | Exit 0 |
| INV-4 | Package `webhook`, `docs/webhook.md`, tests | `git status` | No other source file changed |
| INV-5 | `WebhookExtension.java:57`, one registry per test | Extension `keepsParallelTestsApartWithMatchedOnlyCleanup` | Two threads share a journal and both tests pass |
| INV-6 | All modules | `make fix`, `make precommit` | Exit 0 |

Six faults were put into the code one at a time: WireMock's exclusive time limit, an exclusive time filter, no id check, no sorting, unequal arrays accepted, and an uncaught cleanup failure. At least one test failed for each.

The eight Java examples in `docs/webhook.md` were extracted and compiled against the library.

## Rulings

- Ruling: the registry reads the journal once at creation and ignores the ids it finds. It then asks for webhooks from the newest time it saw, inclusive, by the journal's own clock. The test's clock is never used. TypeScript sends the test's time to WireMock, which returns only later milliseconds, so it can miss the test's own webhook. Cost if wrong: one request per registry, and a registry cannot be created while the server is offline.
- Ruling: a provider must return a stable, unique id for each webhook. MockServer and Mockoon have none, and the TypeScript counter gives a new id on each call, so their providers must derive the id from recorded data. Use the time, a hash of the content, and the position among identical entries. Cost if wrong: older webhooks would be returned as new.
- Ruling: a request that was in flight when the registry was created, and that the server records afterwards, counts as new. Nothing in the journal tells it apart. Cost if wrong: a rare older match.
- Ruling: `received()` also leaves out older webhooks, unlike TypeScript's `getReceived()`. Cost if wrong: call the provider for the whole journal.
- Ruling: matches are returned oldest first, because WireMock lists the newest first and other servers do the opposite. Cost if wrong: one sort.
- Ruling: real WireMock keeps `loggedDate` inside `request`, and the TypeScript sample app keeps it outside. The provider reads both. The sample app also ignores `since` and answers 404 for a missing id, so the provider filters again and accepts 404 on delete. Cost if wrong: a few lines.
- Ruling: a predicate skips absent bodies and bodies that do not fit the type, and the timeout message then names the mismatch. A webhook that passes every matcher with an unfit body throws `WebhookPayloadException`. Cost if wrong: a changed exception.
- Ruling: the timeout message lists webhook bodies, each cut after 1000 characters, and leaves out headers. Cost if wrong: secrets in bodies would reach logs.
- Ruling: a class-level parameter such as in `@BeforeAll` is refused, because a registry belongs to one test. Cost if wrong: one removed check.
- Ruling: `countByCriteria` and `removeByCriteria` exist only on the WireMock provider, because the criteria are WireMock's format. Cost if wrong: two methods.

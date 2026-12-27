---
type: epic
title: "Tests wait for events and webhooks"
parent: initiative-playwright-utils-java
covers: [CAP-5]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
sources: []
companions: [_bmad-output/initiative-playwright-utils-java/contracts.md]
refined: true
risk: medium
---

# Tests wait for events and webhooks

## Description

The `recurse` polling utility and the webhook registry built on it.

## Outcome

A test author waits for an eventual result without sleeps and sees why when it never arrives.

## Invariants

- **INV-1 — API only:** The library shall reference no Playwright `Page`, `BrowserContext` or `Browser` type.
- **INV-2 — Hand-written code:** Agents shall write no Java in `sample-app/backend` or `playwright-tests`.
- **INV-3 — Independent lanes:** Library checks shall pass without the sample backend running.
- **INV-4 — One owner per file:** Each story shall edit only the files that contracts.md assigns to it.
- **INV-5 — Parallel safety:** The library shall behave correctly when JUnit runs tests in parallel.
- **INV-6 — Quality gate:** Every story shall end with `make precommit` passing.

## Requirements

- **E05-REQ-01 — Predicate polling:** WHEN the predicate returns true, `recurse` shall return the command's value.
- **E05-REQ-02 — Assertion polling:** WHEN the assertion block completes without throwing, `recurseUntilAsserted` shall return the command's value.
- **E05-REQ-03 — Assertion retry:** IF the assertion block throws an `AssertionError`, THEN `recurseUntilAsserted` shall retry until the timeout.
- **E05-REQ-04 — Defaults:** The polling utility shall default to a 30-second timeout and a 1-second interval.
- **E05-REQ-05 — Timeout:** IF the timeout passes, THEN the polling utility shall throw `RecurseTimeoutException` with timeout, iterations and last value.
- **E05-REQ-06 — Assertion cause:** IF assertion polling times out, THEN `RecurseTimeoutException` shall carry the last `AssertionError` as its cause.
- **E05-REQ-07 — Command failure:** IF the command throws, THEN the polling utility shall stop with `RecurseCommandException` naming the iteration.
- **E05-REQ-08 — Predicate failure:** IF the predicate throws anything except `AssertionError`, THEN the polling utility shall stop with `RecursePredicateException`.
- **E05-REQ-09 — Progress log:** WHERE a log message is set, the polling utility shall log it at start and success.
- **E05-REQ-10 — Post callback:** WHEN polling succeeds, the polling utility shall call the post callback with value, iteration and elapsed time.
- **E05-REQ-11 — Template matchers:** The template builder shall support field, partial and predicate matchers that must all pass.
- **E05-REQ-12 — Partial arrays:** The partial matcher shall require arrays of equal length.
- **E05-REQ-13 — Independent copies:** WHEN a caller clones a template builder, changes to the copy shall leave the original unchanged.
- **E05-REQ-14 — Wait for one:** WHEN a matching webhook arrives, the registry shall return it with a typed body.
- **E05-REQ-15 — Wait for several:** WHEN the requested number of matches arrives, the registry shall return exactly that many.
- **E05-REQ-16 — Current test only:** The registry shall ignore webhooks received before it was created.
- **E05-REQ-17 — Timeout report:** IF no match arrives in time, THEN the registry shall throw `WebhookTimeoutException` with matchers and the last ten webhooks.
- **E05-REQ-18 — Broken payloads:** IF a received body is not JSON, THEN the timeout report shall include its raw text.
- **E05-REQ-19 — Matched-only cleanup:** WHERE matched-only cleanup is set, the registry shall delete only the webhooks it matched.
- **E05-REQ-20 — Full reset:** The registry shall reset the whole journal by default after each test.
- **E05-REQ-21 — Cleanup failure:** IF cleanup fails, THEN the extension shall log a warning and keep the test result.
- **E05-REQ-22 — Provider injection:** WHERE a test class names a provider factory, JUnit shall inject a registry backed by that provider.
- **E05-REQ-23 — MockServer:** The MockServer provider shall read received webhooks from MockServer's retrieve endpoint.
- **E05-REQ-24 — Mockoon:** The Mockoon provider shall read received webhooks from Mockoon's admin log.
- **E05-REQ-25 — Client-side filters:** Both providers shall filter by time, method and URL pattern.
- **E05-REQ-26 — No delete by id:** WHEN asked to delete one webhook, both providers shall complete without an error.
- **E05-REQ-27 — Log reset:** WHEN asked to reset, both providers shall clear received requests and keep configured stubs.

## Story Coverage Matrix

| Story | Outcome | Requirements Covered |
| --- | --- | --- |
| **5.1** | Tests poll until a condition holds | E05-REQ-01 to E05-REQ-10 |
| **5.2** | Tests wait for the webhook they expect | E05-REQ-11 to E05-REQ-22 |
| **5.3** | Webhook tests run on MockServer and Mockoon | E05-REQ-23 to E05-REQ-27 |

## Done when

- No test in this repo needs a fixed sleep to observe an asynchronous result.
- A webhook timeout message shows what was expected and what arrived.

## Boundaries

- Non-goal: Kafka client support. `recurse` polls whatever the test reads.
- Non-goal: Simplehook, which is a separate community package.

## References

- parent — _bmad-output/initiative-playwright-utils-java/initiative-playwright-utils-java.md, section Capabilities
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/recurse.md
- docs — ../playwright-utils/docs/webhook.md
- code — ../playwright-utils/src/recurse/recurse.ts, src/webhook

## Notes

- Decision: 2026-12-27 — `recurse` takes a boolean predicate and `recurseUntilAsserted` takes assertions. Java cannot tell the two lambdas apart under one name.

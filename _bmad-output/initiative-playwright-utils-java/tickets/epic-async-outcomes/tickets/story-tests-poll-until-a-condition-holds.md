---
id: 1
type: story
title: "Tests poll until a condition holds"
parent: epic-async-outcomes
covers: [E05-REQ-01, E05-REQ-02, E05-REQ-03, E05-REQ-04, E05-REQ-05, E05-REQ-06, E05-REQ-07, E05-REQ-08, E05-REQ-09, E05-REQ-10]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: ["1.1"]
refined: true
hitl: false
risk: medium
---

# Tests poll until a condition holds

## Description

A test author polls a command until a predicate or a block of assertions passes, and gets the final value back.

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

## Invariants & Boundaries

- Binding invariants: `INV-1` (api only), `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-5` (parallel safety), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E05-REQ-01 | Counter reaches 3 | 3 after three attempts | JUnit |
| E05-REQ-02 | AssertJ block | Value returned | JUnit |
| E05-REQ-03 | Fails twice, then passes | Third value | JUnit |
| E05-REQ-04 | No options | Defaults in the log entry | JUnit |
| E05-REQ-05 | Impossible condition | All three present | JUnit |
| E05-REQ-06 | Failing assertion | Cause present | JUnit |
| E05-REQ-07 | Throws on second call | Iteration 2, original cause | JUnit |
| E05-REQ-08 | Null pointer | Exception with value | JUnit |
| E05-REQ-09 | Custom message | Two entries | JUnit |
| E05-REQ-10 | Callback given | Called once | JUnit |

Verify: Polling a counter until it reaches three returns three after three attempts; an impossible condition times out with the last value.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-async-outcomes/epic-async-outcomes.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/recurse.md
- docs — ../playwright-utils/docs/webhook.md
- code — ../playwright-utils/src/recurse/recurse.ts, src/webhook

---
title: "Tests poll until a condition holds"
ticket: 1
status: built
interactive: false
review: "none"
baseline_revision: "d974e65dc7760da180a71f0236eca1e2057c9f79"
---

# Result: tests poll until a condition holds

## Verification & AC Proof

Paths are relative to `playwright-utils/src/main/java/io/github/muratkeremozcan/playwrightutils/recurse/`. Test names are methods of `RecurseTest`, run with `./gradlew :playwright-utils:test --tests '*RecurseTest'`: 29 passed.

| ID | Implementation | Executed test or command | Observed result |
| --- | --- | --- | --- |
| E05-REQ-01 | `Polling.java:26` | `returnsTheFirstValueThePredicateAccepts` | 3 returned after three attempts |
| E05-REQ-02 | `Recurse.java:89` | `returnsTheValueThatPassesTheAssertions` | List returned |
| E05-REQ-03 | `Polling.java:72` | `retriesWhileTheAssertionsFail` | Third value returned |
| E05-REQ-04 | `RecurseOptions.java:81` | `logsTheDefaultTimeoutAndIntervalWithoutOptions` | Entry holds `timeout: 30s, interval: 1s` |
| E05-REQ-05 | `Polling.java:44` | `reportsTimeoutIterationsAndLastValue` | All three match the run |
| E05-REQ-06 | `Polling.java:77` | `carriesTheLastAssertionErrorAsTheTimeoutCause` | Cause is the last thrown instance |
| E05-REQ-07 | `Polling.java:59` | `stopsWhenTheCommandThrowsAndNamesTheIteration` | Iteration 2, original `IOException` as cause |
| E05-REQ-08 | `Polling.java:72` | `stopsWhenThePredicateThrowsAndKeepsTheValue`, `stopsWhenTheAssertionBlockThrowsSomethingElse` | `RecursePredicateException` with the value and the `NullPointerException` |
| E05-REQ-09 | `Polling.java:102`, `Polling.java:118` | `logsTheMessageAtStartAndSuccess` | Exactly two entries |
| E05-REQ-10 | `Polling.java:93` | `callsThePostCallbackOnceWithTheSuccessfulAttempt` | One call with value, iteration and elapsed time |
| INV-1 | Whole package | PMD rule `ApiOnly` in `make precommit` | No violation |
| INV-2 | Files in `playwright-utils` only | `git status` | No Java in the two hand-written modules |
| INV-3 | `RecurseTest` | `make precommit` with no backend started | Exit 0 |
| INV-4 | Package `recurse`, `docs/recurse.md`, tests | `git status` | No other source file changed |
| INV-5 | `Polling.java`, one instance per run | `keepsParallelRunsApartAndOnTheirOwnThreads` | Two threads share options and keep their own counts |
| INV-6 | All modules | `make fix`, `make precommit` | Exit 0, 38 library tests passed |

Four faults were put into `Polling.java` one at a time: no interrupt restore, no reset of the last failure, no recording of the last failure, and no shortened last wait. At least one test failed for each.

The four Java examples in `docs/recurse.md` were extracted and compiled against the library with JDK 21.

## Rulings

- Ruling: `RecurseOptions<T>` is generic and the methods accept `RecurseOptions<? super T>`. `RecurseOptions.builder()` fits any command, and `RecurseOptions.<Movie>builder()` types the callbacks. Cost if wrong: a breaking change to the options type.
- Ruling: an interrupted wait throws `RecurseInterruptedException`, because a timeout exception would misreport the reason. Cost if wrong: one extra public type.
- Ruling: `recurse` retries when its predicate throws `AssertionError`, and the timeout then carries that error if the last attempt raised it. Cost if wrong: one catch clause.
- Ruling: an attempt that starts before the deadline counts even when it ends later, because the command runs on the calling thread and cannot be cut off. Cost if wrong: a late success becomes a timeout.
- Ruling: the last attempt runs at the deadline. A zero timeout allows one attempt. Cost if wrong: one more or one fewer command call.
- Ruling: `null` is a valid value and no `RecurseInternalException` exists. The TypeScript check rejects every falsy value. Cost if wrong: one added type.
- Ruling: the timeout message omits the last value, as in TypeScript, because responses can hold tokens. Cost if wrong: a message change.
- Ruling: TypeScript's `log: true` and `log: function` became `logAttempts()` and `onAttempt(...)`. Cost if wrong: two builder methods.
- Ruling: there is no JUnit extension, because static methods need no injected state. Cost if wrong: one added class.

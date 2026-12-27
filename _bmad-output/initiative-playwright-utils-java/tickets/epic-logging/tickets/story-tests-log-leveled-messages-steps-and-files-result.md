---
title: "Tests log leveled messages, steps and files"
ticket: 1
status: built
interactive: false
review: "none"
baseline_revision: "d974e65dc7760da180a71f0236eca1e2057c9f79"
---

# Result: tests log leveled messages, steps and files

## Verification & AC Proof

Source paths are relative to `playwright-utils/src/main/java/io/github/muratkeremozcan/playwrightutils/log`. All tests ran with `./gradlew :playwright-utils:test`.

| ID | Implementation | Executed test or command | Observed result |
| --- | --- | --- | --- |
| E02-REQ-01 | `Log.java`, `LogLevel.java` | `LogTest.printsEachLevelInItsOwnForm`, `colorsEachLevelDifferently` | Passed, six distinct entries |
| E02-REQ-02 | `Log.write` | `LogTest.dropsEntriesBelowTheMinimumLevelFromEveryOutput` | Passed, no output for info at minimum `WARNING` |
| E02-REQ-03 | `LogFormat.text` | `LogTest.printsObjectsAsFormattedJson` | Passed, record fields as indented JSON |
| E02-REQ-04 | `LogExtension.java`, `ThreadIdentity.java`, `LogFiles.java` | `LogExtensionTest.writesParallelTestsToTheirOwnFiles` | Passed, two files, 20 entries each, none mixed |
| E02-REQ-05 | `LogFiles.append` | `LogExtensionTest.writesEveryTestToOneFileWhenConsolidated` | Passed, one file with 40 labeled entries |
| E02-REQ-06 | `LogFormat.withoutColors` | `LogTest.stripsColorsFromFiles` | Passed, no escape codes |
| E02-REQ-07 | `LogFormat.prefix`, `ThreadIdentity.threadWorker` | `LogTest.givesEachThreadItsOwnWorkerPrefix`, `LogExtensionTest.prefixesParallelTestsWithDifferentWorkers` | Passed, distinct prefixes |
| E02-REQ-08 | `LogOptions.overriddenBy` | `LogTest.appliesCallOptionsToThatCallOnly` | Passed, the next call prints |
| E02-REQ-09 | `Log.isOn` | `LogTest.switchesOutputsOffByVariable`, `ignoresOtherVariableValues` | Passed for each variable; only the exact value `true` counts |
| E02-REQ-10 | `Log.step(String, StepFunction)` | `LogTest.returnsTheResultOfStep` | Passed, 42 and a step entry |
| E02-REQ-11 | `Log.step(String, StepFunction)` | `LogTest.logsTheFailedStepAndRethrowsTheSameCheckedException`, `logsStepsThatFailAnAssertion` | Passed, error entry and the same exception object |
| Verify | `LogExtension.java`, `LogFiles.java` | `LogExtensionTest.leavesOneReadableFileNamedAfterTheTest` | Passed, nested steps in order in `createsMovie.log` |
| INV-1 | No Playwright type in the package | PMD rule `ApiOnly` in `make precommit` | Passed |
| INV-2 | No Java in Murat's modules | `git status --short` | Changes only in `playwright-utils`, `docs/log.md` and the ticket |
| INV-3 | Unit tests only | `make precommit` with no backend | Exit 0 |
| INV-4 | Package `log`, `docs/log.md` | `git status --short` | No other owner's file changed |
| INV-5 | `ThreadIdentity.java` | `LogExtensionTest.keepsTestsThatRunInsideAnotherOutOfItsFile`, `keepsPooledThreadsOutOfTheNextTestsFile`, `followsTestsThatTimeoutsMoveToAnotherThread` | Passed; the first failed when the thread's test stack was broken on purpose |
| INV-6 | All files | `make precommit` | Exit 0 |

## Rulings

- Ruling: `Log.log` registers with `Loggers` when `Log` is first used, or when `LogExtension` is created. `internal` is frozen, so being on the classpath is not enough. Cost if wrong: features print plain text until one of the two happens.
- Ruling: entries from threads that a test starts go to the shared file. An inherited identity would leak through pooled threads into the next test's file. Cost if wrong: those entries are missing from the test's file.
- Ruling: JUnit can run one test inside another that waits on the same thread, so each thread keeps a stack of tests. A test class without `LogExtension` cannot be recognized, and the docs say to add it to every class. Cost if wrong: entries of an unextended class can land in another test's file.
- Ruling: `consolidated` takes effect while `file` is on and replaces the per-test files, as in TypeScript. Cost if wrong: a user who sets only `consolidated` gets no file.
- Ruling: kill switches win over per-call options. Cost if wrong: a call cannot force output while a switch is on.
- Ruling: every level prints to standard output, as the default console logger does, so entries keep their order. TypeScript sends warnings and errors to standard error. Cost if wrong: tools that watch standard error see nothing.
- Ruling: TypeScript's line length limit is not ported, because it would cut JSON. Cost if wrong: large objects make long entries.
- Ruling: per-test files start again on each run, and the shared file only grows, because several test JVMs can write to it. Cost if wrong: the shared file needs cleaning by hand.

## Review

None, as requested. The parent owns review.

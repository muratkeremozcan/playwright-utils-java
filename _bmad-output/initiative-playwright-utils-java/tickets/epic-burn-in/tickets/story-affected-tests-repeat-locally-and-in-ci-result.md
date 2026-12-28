---
title: "Affected tests repeat locally and in CI"
ticket: 2
status: built
interactive: false
review: "none"
baseline_revision: "c7bde8ee5521f11935262654e31ef7d90bcaa106"
---

# Result: affected tests repeat locally and in CI

## Verification & AC Proof

Code is in `playwright-utils/src/main/java/io/github/muratkeremozcan/playwrightutils/burnin`. Test names without a class are in `BurnInTest`, which uses real git repositories and a stand-in for the Gradle wrapper. The CLI rows ran `make burn-in` with real Gradle in a scratch clone. There the probe tests appended a line to a file on each execution, and the lines were counted.

| ID | Implementation | Executed test or command | Observed result |
| --- | --- | --- | --- |
| E08-REQ-08 | `BurnInRunner.java:162`, `GradleLauncher.java:69` | `make burn-in` with one new stable test; `runsEachSelectedTestThreeTimesByDefault` | Exit 0, 3 executions counted |
| E08-REQ-09 | `BurnInRunner.java:177` | `make burn-in` with a test that fails on its second of three runs; `failsWhenOneRepetitionFailsAndStillRunsTheOthers` | Exit 2 from make, 1 from the runner, 3 executions, summary names repetition 2 and the class |
| E08-REQ-10 | `BurnInRunner.java:72` | `make burn-in` after an edit of `docs/log.md`; `startsNothingForDocumentation` | Exit 0, "The change affects no test. There is nothing to burn in." |
| E08-REQ-11 | `BurnInConfig.java:44`, `config/burn-in.json` | `make burn-in` with `"repeat": 5` in the file, and `REPEAT=5`; `readsPatternsRepeatsAndPercentageFromTheConfigFile` | Exit 0, 5 executions each |
| E08-REQ-12 | `Shard.java:45` | `ShardTest`, `splitsTheTestsIntoBalancedShardsThatCoverEverything`; `SHARD=1/2` and `SHARD=2/2` on four classes | Passed; the parts were disjoint and covered all four |
| E08-REQ-13 | `BurnIn.java:33` | `rejectsAnInvalidShardBeforeAnyAnalysis`; `make burn-in SHARD=3/2` | Passed in a folder without config or repository; non-zero exit |
| E08-REQ-14 | `.github/workflows/burn-in.yml` | `actionlint`; the job's `run` steps executed in order on a local clone, checked out as a merge of the pull request into `origin/main` | Library test: 3 runs, backend steps skipped. `playwright-tests` test: a stub backend was packaged and started, 3 runs. On GitHub: NOT VERIFIED, needs a remote |
| Verify line | `BurnInRunner.java` | Same commands as REQ-08 and REQ-09 | Flaky: non-zero. Stable: three passes |
| INV-1 | No Playwright import in the package | PMD rule `ApiOnly` in `make precommit` | Passed |
| INV-2 | No Java in the two modules | `git diff main --name-only` | None. Stub Java existed only in the scratch clone |
| INV-3 | Tests needing a server are left out while it is down | `make precommit` without a backend; `leavesOutTestsWhoseServerIsDown` | Exit 0 |
| INV-4 | Granted files only | `git diff main --name-only` | `burnin`, its docs page, `Makefile`, one config file, one workflow, one task in `playwright-utils/build.gradle` |
| INV-5 | The runner holds no shared state | Not tested in parallel: two burn-ins in one project folder share `build/burn-in` | NOT VERIFIED |
| INV-6 | All files | `make fix`, `make precommit` after merging main | Exit 0, 542 library tests passed, 138 of them for this package |

Further checks:

- Without `--rerun`, the second and third repetition came from the build cache and the counted executions dropped from 3 to 1.
- Gradle fails with "No tests found for given includes" when a class holds only `docker` tests or is abstract. It passes silently when another selected class has tests. Burn-in names such classes in a warning in both cases and does not fail.
- `REQUIRE_BACKEND=true` with the backend down exits non-zero. Without it, the tests are named and left out, exit 0.
- The library suite also passes with `BASE_URL` set, which `make burn-in` does.

## Rulings

- Ruling: every run starts with Gradle's `--test-dry-run`. It finds classes without runnable tests and gives the test counts for shards. Cost if wrong: about one second more for each burn-in.
- Ruling: a class without runnable tests, or with skipped tests only, gives a warning and exit 0. Cost if wrong: a change that only touches `docker` tests merges with a warning.
- Ruling: `playwright-tests` is left out with a warning while the backend is down. CI passes `REQUIRE_BACKEND=true`, so it fails there. Cost if wrong: a contributor overlooks the warning, and CI catches it.
- Ruling: all repetitions run after a failure, to show how often a test fails. Cost if wrong: longer failing runs.
- Ruling: an init script moves the reports to `build/burn-in`, turns off the no-match failure and forces `ignoreFailures = false`. Cost if wrong: a project whose Test tasks forbid late changes needs another way in.
- Ruling: the config is JSON, read strictly. It lists the modules, because the analyzer needs them. Cost if wrong: a new module must be added by hand.
- Ruling: CI uses one job without shards. Cost if wrong: add a matrix that sets `SHARD`.
- Ruling: a small generated script starts the runner on the JDK 21 toolchain, so an older default JDK works. Cost if wrong: one task to maintain.

## Review

Medium review by one independent Codex reviewer. Five findings:

- Fixed: the server check could wait for an endless response body. It now sends `HEAD`.
- Fixed: a test passed without the custom test patterns it names.
- Fixed in the docs: two burn-ins in one checkout share `build/burn-in`, so run one at a time.
- Rejected: classes with only parameterized tests are skipped. A real `--test-dry-run` of `PathPatternsTest` reports both of its methods.
- Rejected: `"folder": false` in the config is read as text. No person or tool writes that.

Codex Security: skipped at Murat's request.

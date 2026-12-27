---
title: "Tokens are stored and reused per user"
ticket: 1
status: built
interactive: false
review: "none"
baseline_revision: "d974e65dc7760da180a71f0236eca1e2057c9f79"
---

# Result: tokens are stored and reused per user

## Verification & AC Proof

Source paths are relative to `playwright-utils/src/main/java/io/github/muratkeremozcan/playwrightutils/auth`. Each test ran with `./gradlew :playwright-utils:test`.

| ID | Implementation | Executed test | Observed result |
| --- | --- | --- | --- |
| E06-REQ-01 | `AuthProvider.java:11`, `AuthSession.java:107` | `AuthSessionTest.takesEverythingAboutAuthenticationFromTheProvider`, `logsInThroughTheCallersRequestContextAndStoresStateThatPlaywrightLoads` | Passed. The stub saw environment, user, extraction, expiry and login |
| E06-REQ-02 | `AuthSession.java:41` | `AuthSessionTest.namesTheSetupCallUntilProviderIsConfigured` | Passed. The message names `AuthSession.configure(provider)` |
| E06-REQ-03 | `TokenFolder.java:39` | `AuthSessionTest.storesEachUserInTheirOwnFile`; default folder: `AuthSessionProcessTest` | Passed. One file per environment and user, `.auth/local/default/storage-state.json` by default |
| E06-REQ-04 | `AuthSession.java:107` | `AuthSessionTest.reusesValidTokenEvenInAnotherSession` | Passed. Zero further logins |
| E06-REQ-05 | `AuthSession.java:118` | `AuthSessionTest.replacesAnExpiredTokenWithOneLogin`, `replacesFileWithoutTokenWithOneLogin` (6 contents), `replacesTokenThatTheProviderCannotCheck` | Passed. One login each, file replaced |
| E06-REQ-06 | `FolderLock.java:42` | `AuthSessionTest.logsInOnceForTwentyParallelRequests`, `sharesTheLockWhenTheFolderIsReachedThroughLink` | Passed. 20 threads, one login, one token |
| E06-REQ-07 | `FolderLock.java:60`, `TokenFolder.java:80` | `AuthSessionProcessTest`, 3 tests with two JVMs each | Passed. The second JVM waits and reuses the token; it takes over when the first is killed; 80 renewals leave whole JSON and the last login on disk |
| E06-REQ-08 | `AuthSession.java:89`, `TokenFolder.java:95` | `AuthSessionTest.clearsOnlyTheNamedUser`, `clearsNothingWhenNothingIsStored` | Passed. The other user's token stays |
| Names stay inside the storage folder | `TokenFolder.java:139` | `AuthSessionTest.keepsEveryNameInsideOneFolder` (9 names), `rejectsBlankName`, `neverSharesTokenBetweenNamesThatDifferInCase` | Passed |
| Owner-only files | `TokenFolder.java:39`, `TokenFolder.java:104` | `AuthSessionTest.letsOnlyTheOwnerReadTheFiles` | Passed on macOS: files `rw-------`, folders `rwx------`. Windows: NOT VERIFIED |
| Tokens never logged | `AuthSession.java`, `StorageState.java` | `AuthSessionTest.neverLogsTokenValue`, `StorageStateTest.rejectsWhatIsNoJsonObjectWithoutQuotingIt` | Passed |
| INV-1 | PMD rule `ApiOnly` | `make precommit` | Exit 0 |
| INV-2 | No file added in the two modules | `git diff --stat main` | Only `auth`, its docs page and ticket files |
| INV-3 | Tests use WireMock and stubs | `make precommit` with no backend | Exit 0 |
| INV-4 | Package `auth`, `docs/auth-session.md` | `git diff --stat main` | No other file changed |
| INV-5 | `FolderLock.java` | The thread and process tests above, `letsDifferentUsersLogInAtTheSameTime` | Passed |
| INV-6 | none | `make fix`, `make precommit` | Exit 0 |

The tests catch real faults. Each of these temporary changes failed at least one of them: no file lock, a blocking file lock, no thread lock, writing in place, no case check. Without the thread lock, only the test for a login that asks for its own token failed, because the JVM also refuses overlapping file locks.

The Java examples in `docs/auth-session.md` compile against the library.

## Rulings

- Ruling: `isExpired` has no default. A forgotten check would hand out dead tokens forever. Cost if wrong: one extra method in each provider.
- Ruling: `login` only logs in, and the library stores the result. TypeScript providers repeat the storage code. Cost if wrong: a provider cannot skip the storage.
- Ruling: the file lock is polled every 20 ms. A blocking lock failed in the two-JVM test with `Resource deadlock avoided`, because the system tracks lock owners per process. Cost if wrong: up to 20 ms of extra waiting.
- Ruling: the lock file is `session.lock` and stays on disk. The TypeScript library treats `storage-state.json.lock` as a held lock. Cost if wrong: one small file per user.
- Ruling: there is no memory cache. A cache would miss tokens that another process cleared or renewed. Cost if wrong: one file read per request for a token.
- Ruling: unsafe characters in names are percent-encoded, and blank names are rejected. Cost if wrong: such names get another folder than in TypeScript.
- Ruling: names that differ only in case throw on a file system that ignores case. They would share one token. Cost if wrong: rename one user.
- Ruling: waiting has no time limit and can be interrupted. A login ends through its own request timeout. Cost if wrong: add an option.

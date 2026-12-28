---
title: "Tests receive a token for the user they name"
ticket: 2
status: built
interactive: false
review: "none"
baseline_revision: "373f47204fd929a764e96236e4f868ef95385c71"
---

# Result: tests receive a token for the user they name

## Verification & AC Proof

Source paths are relative to `playwright-utils/src/main/java/io/github/muratkeremozcan/playwrightutils/auth`. Unless named otherwise, tests are in `AuthSessionExtensionTest`. They ran with `make precommit`: 490 library tests passed, 71 of them in `auth`, none failed or skipped.

| ID | Implementation | Executed test | Observed result |
| --- | --- | --- | --- |
| E06-REQ-09 | `AuthSessionExtension.java:44` | `injectsTheDefaultUserThenTheNamedUserThenNobody`, `worksNextToParameterizedArguments` | Passed. The parameter holds the default user's token |
| E06-REQ-10 | `AuthSessionExtension.java:62`, `AuthSessionExtension.java:74` | `prefersTheParameterThenTheMethodThenTheClass`, `letsNestedAndDerivedClassesInheritAnnotations`, `findsAnnotationsInsideComposedOnes`, `givesConstructorAndSetUpTheUserOfTheTest` | Passed. The method's user overrides the class's |
| E06-REQ-11 | `AuthSessionExtension.java:62` | `prefersTheParameterThenTheMethodThenTheClass` | Passed. One test received the tokens of `owner`, `editor` and `admin` |
| E06-REQ-12 | `AuthSessionExtension.java:52` | `injectsTheDefaultUserThenTheNamedUserThenNobody`, `turnsAuthOffForClassAndBackOnForMethod`, `namesTheSetupCallWhenNoProviderIsConfigured` | Passed. Empty token, zero logins, no provider needed |
| E06-REQ-13 | `AuthSession.java:126` | `readsTheEnvironmentFromTheVariable`, `AuthSessionTest.takesTheEnvironmentFromTheVariableUnlessTheCallerNamesOne`, `AuthSessionProcessTest.readsTheEnvironmentVariableOfTheProcess` | Passed. Set: `staging`. Unset or blank: `local`. The last test sets the real variable of a JVM |
| E06-REQ-14 | `AuthSession.java:163` | `failsTheTestWithUserAndEnvironmentWhenTheLoginFails` | Passed. JUnit reports `Login failed as user 'admin' in environment 'staging'` |
| Verify: one class, three tests | `AuthSessionExtension.java:44` | `injectsTheDefaultUserThenTheNamedUserThenNobody` | Passed. Default token, `admin` token, empty token |
| Missing provider | `AuthSession.java`, `configured()` | `namesTheSetupCallWhenNoProviderIsConfigured` | Passed. The test fails and names `AuthSession.configure(provider)` |
| Fresh request context per login, disposed afterwards | `AuthSessionExtension.java:89` | `givesEachLoginItsOwnRequestContext`, `disposesTheRequestContextAfterTheLogin`, `disposesTheRequestContextOfFailedLogin` | Passed. Four logins over HTTP sent no cookie |
| No Playwright for a stored token | `AuthSession.java:80` | `AuthSessionTest.opensRequestContextOnlyForLogin` | Passed. The supplier was not called |
| INV-1 | PMD rule `ApiOnly` | `make precommit` | Exit 0 |
| INV-2 | No file added in the two modules | `git diff --stat main` | Only `auth`, its docs page and ticket files |
| INV-3 | Tests use WireMock and stubs | `make precommit` with no backend | Exit 0 |
| INV-4 | Package `auth`, `docs/auth-session.md` | `git diff --stat main` | No other file changed |
| INV-5 | `AuthSessionExtension.java:44` | `keepsParallelTestsApartAndSharesOneLogin` | Passed. Two threads, one login for the shared user |
| INV-6 | none | `make fix`, `make precommit` | Exit 0 |

The tests catch real faults. Each of these temporary changes failed at least one of them: default constructor scope, no disposal, a shared request context, no lookup on the declaring method, no lookup on enclosing classes, an eager request context, no read of the real environment variable.

The complete Java examples in `docs/auth-session.md` compile against the library.

## Fixes to the token storage

| Finding | Executed test | Observed result |
| --- | --- | --- |
| `extractToken` that throws or returns null for a fresh login let the raw exception escape, token included | `AuthSessionTest.hidesTheMessageOfProviderThatCannotReadItsOwnLogin`, `namesUserAndEnvironmentWhenTheProviderExtractsNull` | Failed before the fix, passed after it. The message names user, environment and exception class. There is no cause |
| The main docs example used one request context for two users | Example compiled | `admin` logs in through a second context |

## Rulings

- Ruling: `AuthSession` reads `TEST_ENV` for plain calls, the extension and `clearToken`. TypeScript's storage helpers do the same, and one run then has one token folder per user. Cost if wrong: move the lookup into the extension.
- Ruling: a provider sees `TEST_ENV` as the requested environment and has the last word. Cost if wrong: a provider that ignores the request also ignores the variable.
- Ruling: `@AuthSessionEnabled(false)` wins over any named user, as `authSessionEnabled` does in TypeScript. Cost if wrong: a method that names a user must also turn auth back on.
- Ruling: a `@BeforeEach` or constructor parameter gets the user of the test about to run. An annotation on the `@BeforeEach` method itself wins. Cost if wrong: name the user on the parameter.
- Ruling: `@AuthToken` on a type other than `String` fails with its own message. Cost if wrong: another extension cannot claim that parameter.

## Review


Medium review by one independent reviewer. One finding, fixed: an `AssertionError` from the provider's `extractToken` or `isExpired` escaped with its message, which could quote the token.

Codex Security: skipped at Murat's request.

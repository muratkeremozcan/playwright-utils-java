---
title: "Tests send typed requests with automatic retry"
ticket: 1
status: built
interactive: false
review: "none"
baseline_revision: "d974e65dc7760da180a71f0236eca1e2057c9f79"
---

# Result: tests send typed requests with automatic retry

## Verification & AC Proof

Paths are relative to `playwright-utils/src/main/java/io/github/muratkeremozcan/playwrightutils/api/`. Tests run against WireMock on a local port. `ApiRequestTest` has 58 test runs, `ApiRequestExtensionTest` 5 and `ApiRetryConfigTest` 4. All 67 pass.

| ID | Implementation (file:line) | Executed Test / Command | Observed Result |
| --- | --- | --- | --- |
| E03-REQ-01 | `ApiRequest.java:68` | `ApiRequestTest.sendsEveryMethod` | Stub recorded all six methods |
| E03-REQ-02 | `JsonBodies.java:33` | `ApiRequestTest.returnsStatusAndTypedBody`, `readsGenericTypes`, `readsUntypedJsonAsTree` | 201 with a filled record; a typed list; a JSON tree |
| E03-REQ-03 | `ApiRequestBuilder.java:205` | `ApiRequestTest.prefersTheExplicitBaseUrl`, `usesTheConfiguredBaseUrlWhenTheExplicitOneIsBlank`, `usesTheRawPathWithoutBaseUrl` | Expected URL each time |
| E03-REQ-04 | `ApiRequestBuilder.java:210` | `ApiRequestTest.joinsBaseUrlAndPathWithOneSlash` | `/api/movies` for four slash combinations and for doubled slashes |
| E03-REQ-05 | `JsonBodies.java:33` | `ApiRequestTest.parsesJsonContentTypes`, `returnsTextAsString` | Record; string |
| E03-REQ-06 | `JsonBodies.java:55` | `ApiRequestTest.warnsAndReturnsNullBodyForBrokenJson`, `returnsNullBodyForOtherContentTypes`, `keepsTheRawBodyWhenItDoesNotFitTheType` | Status kept, null body, one warning for a failed parse |
| E03-REQ-07 | `ApiRequestBuilder.java:154`, `ApiRetryConfig.java:58` | `ApiRequestTest.retriesTransientServerErrors`, `retriesByDefault`, `ApiRetryConfigTest.doublesTheDelayUpToTheMaximum` | Two failures and then 200 take three calls, for 500, 502, 503 and 504; delays double from 100 ms to 5 s |
| E03-REQ-08 | `ApiRequestBuilder.java:154` | `ApiRequestTest.returnsOtherErrorsWithoutRetry` | One call for each of six 4xx codes and 501 |
| E03-REQ-09 | `ApiRequestBuilder.java:154` | `ApiRequestTest.returnsTheLastResponseWhenRetriesRunOut` | 503 with its body after four calls |
| E03-REQ-10 | `ApiRequestBuilder.java:170` | `ApiRequestTest.throwsWithTheCauseWhenEveryAttemptFailsToConnect` | `ApiNetworkException` with Playwright's error as cause; the header value is absent from message and log |
| E03-REQ-11 | `ApiRetryConfig.java`, `none()` | `ApiRequestTest.sendsOnceWithoutRetries` | One call, 500 |
| E03-REQ-12 | `ApiRequestBuilder.java:187` | `ApiRequestTest.appliesTheTimeoutToTheRequest` | `ApiNetworkException` caused by `TimeoutError`, for 1 ms and 0.5 ms |
| E03-REQ-13 | `ApiRequestExtension.java:39` | `ApiRequestExtensionTest.injectsWorkingUtility` | Request succeeds |
| INV-1 | Package `api` | PMD rule `ApiOnly` in `make precommit` | No violation |
| INV-2 | No file in the two hand-written modules | `git status --short` | Only `api`, its docs page, its tests and this file |
| INV-3 | WireMock stubs | `make precommit` with no backend | Exit 0 |
| INV-4 | Package `api`, `docs/api-request.md` | `git status --short` | No other package changed |
| INV-5 | `ApiRequestExtension.java:39` | `ApiRequestExtensionTest.keepsParallelTestsApart`, `keepsTheLoginCookieInsideItsTest` | Parallel tests send only their own cookie; the next test on the same thread sends none |
| INV-6 | All files | `make fix`, `make precommit` on the baseline revision | Exit 0, 76 tests passed |

Two deliberate faults in the extension, a shared request context and a shared store key, each made at least one isolation test fail. The Java examples of `docs/api-request.md` compiled in a throwaway test class.

NOT VERIFIED: a passing `make precommit` together with `main` at `b05926d`. All tests passed on that combination, and PMD failed on two unnecessary `@SuppressWarnings` entries in `recurse/Polling.java`, lines 58 and 71. That file belongs to another story, so this branch starts from the baseline.

## Rulings

- Ruling: a timeout is an `ApiNetworkException` whose cause is `TimeoutError`, and it is retried; TypeScript treats every failed attempt this way; a slow endpoint takes up to four timeouts to fail.
- Ruling: `ApiNetworkException` is thrown with zero retries too; callers catch one type; differs from TypeScript, which throws Playwright's error.
- Ruling: JSON that does not fit the requested type gives a null body and a warning; error responses often have another shape, and the status must stay readable; a type mistake appears as a null body.
- Ruling: types that end in `+json` are JSON; Spring sends errors as `application/problem+json`; none known.
- Ruling: `send()` returns `ApiResponse<JsonNode>`; a tree is typed and easy to read; callers who want maps name the type.
- Ruling: Jackson writes request bodies to bytes; Playwright uses Gson, which ignores Jackson annotations; a default `Content-Type` of the request context is overridden for object bodies.
- Ruling: messages and warnings carry only the reason from Playwright's error; its full text lists request headers, tokens included; the cause still holds the full text.
- Ruling: `testStep` became `logStep`; Playwright Java has no test steps; callers that poll turn it off to keep the log short.
- Ruling: a base URL is joined to every path, full URLs included; this is the required order and matches TypeScript; calling another host needs `baseUrl(...)`.

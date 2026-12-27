---
title: "Generated operations drive typed requests"
ticket: 2
status: built
interactive: false
review: "none"
baseline_revision: "1a8f844233832c15c857c44bd13193dcc5fd475b"
---

# Result: generated operations drive typed requests

## Verification & AC Proof

Paths are relative to `playwright-utils/src/main/java/io/github/muratkeremozcan/playwrightutils/api/`. HTTP tests run against WireMock on a local port. `OperationRequestTest` has 13 test runs, `QueryParametersTest` 7 and `ApiOperationCompilationTest` 10. All 30 pass, and so do the 58 runs of `ApiRequestTest`.

| ID | Implementation (file:line) | Executed Test / Command | Observed Result |
| --- | --- | --- | --- |
| E03-REQ-14 | `ApiRequest.java:75`, `ApiOperation.java:26` | `OperationRequestTest.sendsTheBodyAndReturnsTheResponseTypeOfTheOperation`, `needsNoInputsForAnOperationWithoutBodyAndQuery` | POST to `/movies` with the JSON body gives 201 and a filled record; GET needs no body, query or type argument |
| E03-REQ-15 | `OperationRequestBuilder.java:24`, `:36` | `ApiOperationCompilationTest.rejectsInputsOfAnotherType`, control `acceptsTheTypesOfTheOperation` | Six wrong inputs each give one "cannot be converted to" error; three control snippets compile |
| E03-REQ-16 | `QueryParameters.java:26` | `OperationRequestTest.sendsNestedQueryInBracketNotation`, `QueryParametersTest.flattensObjectsAndListsToAnyDepth` | `filter[tags][0]=a%26b&filter[tags][1]=c+d` on the wire, with encoded brackets; objects in lists and lists in lists work |
| E03-REQ-17 | `QueryParameters.java:36` | `QueryParametersTest.omitsNullsAndEmptyContainersAndKeepsEmptyText`, `OperationRequestTest.sendsNoQueryWhenEveryValueIsNullOrEmpty` | Null fields are absent; the URL has no query when nothing is left |
| E03-REQ-18 | `ApiRequestBuilder.java:191` | `OperationRequestTest.sendsTheRawParameterWhenTheTypedQueryHasTheSameKey` | Raw values sent once each, set before or after the typed query |
| E03-REQ-19 | `OperationRequestBuilder.java:53` | `OperationRequestTest.retriesTransientServerErrors`, `appliesTheTimeout`, `sendsHeadersToTheGivenBaseUrl`, `logsOneStepUnlessDisabled` | Three calls for two retries; `ApiNetworkException` caused by `TimeoutError`; headers received |
| INV-1 | Package `api` | PMD rule `ApiOnly` in `make precommit` | No violation |
| INV-2 | No file in the two hand-written modules | `git status --short` | Only `api`, its docs page, its tests and this file |
| INV-3 | WireMock stubs | `make precommit` with no backend | Exit 0 |
| INV-4 | Package `api`, `docs/api-request.md` | `git status --short` | No other package changed, `ApiResponse` untouched |
| INV-5 | `QueryParameters.java`, `ApiOperation.java` | Code inspection | Operations are immutable; each call has its own builder; no shared mutable state was added |
| INV-6 | All files | `make fix`, `make precommit` with `main` at `c7bde8e` merged | Exit 0, 337 library tests passed |

Two deliberate faults, a typed query that wins over raw parameters and an unchecked body type, made the matching tests fail. The Java examples of the new docs section compiled in a throwaway class.

## Rulings

- Ruling: `java.time` values in a typed query are sent in ISO format; the TypeScript serializer drops a `Date` object without a word, and a filter that vanishes makes a test pass for the wrong reason; to match TypeScript exactly, `QueryParameters` would have to skip them.
- Ruling: Jackson reads the query object; generated names such as `page_size`, enums and optional values then follow the same rules as a body; a query class that Jackson cannot read fails.
- Ruling: `Void` marks a missing body or query, as `never` does in TypeScript; one operation type covers every case; the declaration of the operation names it, and callers do not.
- Ruling: a query without named fields, such as a list, throws `IllegalArgumentException`; TypeScript sends its indexes as names; none known.
- Ruling: an unsupported or lower-case method throws `IllegalArgumentException` when the operation is created; TypeScript rejects it at compile time and when the request is sent.
- Ruling: raw parameters are `param` and `params` on an operation call, because `query` takes the typed object there; `query(name, value)` on plain requests is unchanged.
- Ruling: whole numbers in a `double` keep Java's text form, such as `5.0`; plain requests do the same; JavaScript sends `5`.

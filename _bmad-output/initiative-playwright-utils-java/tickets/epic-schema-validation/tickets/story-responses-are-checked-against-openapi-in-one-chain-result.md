---
title: "Responses are checked against OpenAPI in one chain"
ticket: 2
status: built
interactive: false
review: "none"
baseline_revision: "0d09878e2485dd5e28243aa19f792c4700adef72"
---

# Result: responses are checked against OpenAPI in one chain

## Verification & AC Proof

Sources are in `playwright-utils/src/main/java/io/github/muratkeremozcan/playwrightutils/`, in the packages `schema` and `api`. Tests are in the same packages under `src/test/java`.

| ID | Implementation | Executed test or command | Observed result |
| --- | --- | --- | --- |
| E04-REQ-09 | `ApiResponse.java:74` | `ApiResponseValidationTest.returnsTheResponseWithItsResult`, `checksFieldsThatTheTypeLacks` against WireMock | Status, typed body and result are present; a missing field that the record lacks fails at `/data/director` |
| E04-REQ-10 | `SchemaValidatorExtension.java:21` | `SchemaValidatorExtensionTest.injectsStandaloneValidator`, `ApiResponseValidationTest.givesTheSameResultAsTheStandaloneValidator` | Injected into constructor, lifecycle method and test; chained and standalone errors are equal |
| E04-REQ-11 | `OpenApiDocument.java:57` | `ApiResponseValidationTest.returnsTheResponseWithItsResult`, `OpenApiLookupTest.usesTheDocumentedSchemaWithoutStrictMode`, `SampleSpecsTest` | The POST `/movies` 200 schema is used |
| E04-REQ-12 | `SchemaValidator.java:94` | `OpenApiLookupTest.warnsAndRequiresNumericStatusWhenTheLookupFindsNothing`, `neverPassesSilentlyWhenNoOperationIsNamed` | One warning for each gap; a numeric status passes, a text or missing one fails |
| E04-REQ-13 | `OpenApiOperation.java:18` | `OpenApiStrictTest.describesEachGap` | The message names the path, the method, or both |
| E04-REQ-14 | `OpenApiDocument.java:57` | `OpenApiStrictTest.describesEachGap` | Distinct messages for path, method, status and JSON schema |
| E04-REQ-15 | `PathTemplate.java:29` | `OpenApiStrictTest.matchesConcretePathsToTheirTemplate`, `PathTemplateTest` | `/movies/42` finds `/movies/{id}`; an exact path wins |
| E04-REQ-16 | `OpenApiDocument.java:76` | `OpenApiStrictTest.triesTheExactStatusThenItsRangeThenTheDefault` | 404, `4XX`, `5xx` and `default` are used in that order |
| E04-REQ-17 | `OpenApiSchemaExtractor.java:68` | `OpenApiStrictTest.followsRecursiveSchemasAtAnyDepth`, `validatesReferencesInsideCompositions` | Violation found at `/children/0/children/0/name` |
| E04-REQ-18 | `OpenApiReferences.java:72` | `OpenApiStrictTest.namesReferencesThatLeadNowhere`, `namesEveryBrokenReference` | Each message quotes the reference |
| E04-REQ-19 | `OpenApi30Keywords.java:16`, `OpenApiSchemaExtractor.java:68` | `OpenApiVersionsTest`, 30 tests | `nullable` admits null in 3.0 only; a type union admits null in 3.1 |
| E04-REQ-20 | `SchemaSources.java`, `OpenApiSchemaExtractor.java:68` | `OpenApiLookupTest.leavesTheDocumentOfTheCallerUnchanged` | Equal text before and after |
| INV-1 | `api`, `schema` | PMD rule `ApiOnly` in `make precommit` | No violation |
| INV-2 | No change in the two modules | `git status --short` | No Java added there |
| INV-3 | `api`, `schema` | `make precommit` without a backend | Exit 0 |
| INV-4 | `schema`, `ApiResponse`, their tests and resources, `docs/schema-validation.md` | `git status --short` | Only owned files changed |
| INV-5 | `SchemaValidator.java` | `OpenApiLookupTest.keepsResultsApartAcrossThreads` | 100 concurrent validations, each with its own result |
| INV-6 | All | `make fix`, `make precommit` after the merge of `main` | Exit 0 for both; 213 tests in `schema` and `ApiResponse*`, 0 failures |

Extra checks:

- `SampleSpecsTest` runs every documented status of `openapi.json`, `openapi.yml` and the nested-reference sample through strict mode, with a valid and a broken body. A second test compares its list with the documents, so no status is left out.
- `ApiResponseWithoutSchemaLibraryTest` loads `ApiResponse` with a class loader that hides the schema library. The class works, and a validation names the library to add.
- The six Java examples of the docs page compile against the code.

## TypeScript cases that were not ported

- `returns the documented schema without resolving it in place`: the Java result does not hold the schema.
- `matches the legacy regex on random input` in `path-template.test.ts`: Java has no legacy pattern to compare with. `PathTemplateTest.readsUnusualBraces` covers most of the fixed brace cases through matching, with expected values written by hand.
- The result's `schemaFormat` assertions in the Playwright specs: the Java result does not hold the format.
- The ban on `null` bodies outside strict mode: the schema decides in Java.
- The live-backend specs: library tests run without a backend, so WireMock and the sample documents replace it.

Expected messages differ in wording. The tests compare paths, and full Java messages where the message is the requirement.

## Rulings

- Ruling: `validateSchema` attaches the result to the response and returns that same response, as E04-REQ-09 says. Cost if wrong: one mutable field.
- Ruling: `validationResult()` throws `IllegalStateException` on a response that was not validated. Cost if wrong: return an `Optional`.
- Ruling: an empty or unreadable body fails in the chain, even if the schema admits null. Cost if wrong: one check.
- Ruling: templates, status ranges and nested references work without strict mode too. Cost if wrong: a second lookup.
- Ruling: every lookup gap without strict mode logs a warning, including a missing operation. TypeScript stays silent there. Cost if wrong: one condition.
- Ruling: the fallback requires a numeric `status` only. TypeScript also needs `data` to be an object. Cost if wrong: one entry in a map.
- Ruling: a broken reference in a schema that was found fails in both modes. Cost if wrong: one catch clause.
- Ruling: `at()` and `strict()` fail with a schema that is no OpenAPI document. TypeScript ignores them. Cost if wrong: remove one check.
- Ruling: `*/*` and `application/*` count as JSON when no JSON type is documented, because springdoc writes `*/*` by default. TypeScript reports no JSON schema. Cost if wrong: two entries in a list.
- Ruling: `$id`, `$anchor` and references to them resolve inside 3.1 documents, also where TypeScript rejects named anchors. `$dynamicRef` fails with its name. Cost if wrong: one class.
- Ruling: all versions run on the 2020-12 dialect after the old keywords are rewritten. Cost if wrong: one conversion class.
- Ruling: an unknown document version fails in both modes. Cost if wrong: one method.
- Ruling: the status is a required argument of `at`. TypeScript defaults to 200. Cost if wrong: one overload.

## Review

Medium review by one independent Codex reviewer. Four findings:

- Fixed: `validateSchema` returned a copy. The requirement asks for the response itself.
- Fixed in the docs: an empty text body counts as an empty string.
- Rejected: decimals in the checked tree round to a double. It only matters beyond 15 significant digits, and the typed body keeps every digit.
- Rejected: `$dynamicRef` is unsupported. It fails with a clear message and never passes silently. Recursive schemas work through `$ref`.

Codex Security: skipped at Murat's request.

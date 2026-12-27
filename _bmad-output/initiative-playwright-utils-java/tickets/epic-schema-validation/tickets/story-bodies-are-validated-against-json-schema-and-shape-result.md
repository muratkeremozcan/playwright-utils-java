---
title: "Bodies are validated against JSON Schema and shape"
ticket: 1
status: built
interactive: false
review: "none"
baseline_revision: "d974e65dc7760da180a71f0236eca1e2057c9f79"
---

# Result: bodies are validated against JSON Schema and shape

## Verification & AC Proof

All tests are in `playwright-utils/src/test/java/io/github/muratkeremozcan/playwrightutils/schema/`. The sources are in the same package under `src/main/java`.

| ID | Implementation | Executed test or command | Observed result |
| --- | --- | --- | --- |
| E04-REQ-01 | `SchemaSources.java:16`, `YamlReader.java` | `SchemaValidatorTest.givesTheSameResultForEverySchemaSource`, `resolvesYamlAliasesAndMergeKeys` | Map, JSON file and YAML file give equal errors |
| E04-REQ-02 | `JsonSchemaEngine.java:29` | `SchemaValidatorTest.reportsEveryViolationWithItsPathAndValues` | Four violations, four paths |
| E04-REQ-03 | `SchemaValidator.java:49`, `ValidationException.java` | `SchemaValidatorTest.throwsAnExceptionThatListsPathsAndValues` | Exception holds the result; both paths, expected and actual values are in the message |
| E04-REQ-04 | `SchemaValidator.java:49`, `ValidationMode.java` | `SchemaValidatorTest.returnsTheFailedResultInReturnMode` | `success` is false, two errors, no exception |
| E04-REQ-05 | `Shape.java:134` | `ShapeTest.reportsNestedMismatches`, `acceptsListedValuesAndIgnoresTheOthers` | Six mismatches with paths; matching values pass |
| E04-REQ-06 | `Shape.java:142` | `ShapeTest.appliesConditionsToTheActualValue`, `acceptsPredicatesInsideMaps` | 1900 and 2021 pass, 1899 fails |
| E04-REQ-07 | `SchemaSources.java:31` | `SchemaValidatorTest.namesTheResolvedPathOfMissingFiles` | Absolute, normalized path in the message, JSON and YAML |
| E04-REQ-08 | `SchemaValidator.java:65`, `SchemaSources.java:50` | `MissingLibraryTest`, four tests with a class loader that hides the library | Each message names its Gradle coordinate; JSON validation works without the YAML library |
| INV-1 | `schema` package | PMD rule `ApiOnly` in `make precommit` | No violation |
| INV-2 | No change in the two modules | `git status --short` | No Java added there |
| INV-3 | `schema` package | `make precommit` without a backend | Exit 0 |
| INV-4 | `schema` package, its tests and resources, `docs/schema-validation.md` | `git status --short` | Only owned files changed |
| INV-5 | `SchemaValidator.java`, `JsonSchemaEngine.java` | `SchemaValidatorTest.keepsResultsApartAcrossThreads` | 200 concurrent validations, each with its own result |
| INV-6 | All | `make fix`, `make precommit` after the merge of `main` | Exit 0 for both; 49 tests in this package, 0 failures |

The four Java examples of the docs page compile against the code (`javac`, exit 0).

## Rulings

- Ruling: `options()` returns immutable options whose methods return changed copies. The agreed call `at("/movies", "POST", 200).strict()` has no `build()`. Cost if wrong: a builder has to be added beside it.
- Ruling: `validateSchema(schema, body, options)` takes the schema as `Object`, and a `String` is a file path. The agreed chained call passes a bare path. Cost if wrong: typed overloads.
- Ruling: `ValidationResult` is a final class with a package-private constructor, so new accessors break no caller. It leaves out the schema, format, time and UI data of the TypeScript result. Cost if wrong: add accessors.
- Ruling: a schema that cannot be used follows the mode, as in TypeScript. It gives a result with one error under the path `schema`. Cost if wrong: such failures always throw.
- Ruling: every path is a JSON Pointer, for schema and shape errors alike. A missing or unwanted field is named by its own path. Cost if wrong: one method in `JsonPaths` and one in `JsonSchemaEngine`.
- Ruling: a schema without `$schema` follows JSON Schema 2020-12. TypeScript uses draft 7. Cost if wrong: one constant.
- Ruling: `format` is not checked under any draft, as in TypeScript. Cost if wrong: one setting.
- Ruling: the schema is checked against its metaschema first, because the library accepts a misspelled `type`. Cost if wrong: remove one call.
- Ruling: YAML is read with the parser that `jackson-dataformat-yaml` brings, because Jackson reads an alias as text. Cost if wrong: one class.
- Ruling: the 1 MB body limit and the ban on `null` bodies are left out. The schema decides. Cost if wrong: one check.

## Not covered

- An OpenAPI document passed as a schema is read as plain JSON Schema. It has no matching keywords, so any body passes until the OpenAPI lookup exists.

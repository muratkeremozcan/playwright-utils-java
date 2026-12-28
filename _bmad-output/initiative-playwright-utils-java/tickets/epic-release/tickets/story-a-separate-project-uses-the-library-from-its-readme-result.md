---
title: "A separate project uses the library from its README"
ticket: 1
status: built
interactive: true
review: "medium"
baseline_revision: "5e5c03791188ead24949fabafa6dcbf553e128e9"
---

# Result: a separate project uses the library from its README

## Verification & AC Proof

| ID | Implementation (file:line) | Executed Test / Command | Observed Result |
| --- | --- | --- | --- |
| E11-REQ-01 | `playwright-utils/build.gradle:77`, `Makefile:69` | `make publish-local` | Published `playwright-utils-0.1.0-SNAPSHOT.jar`, `-sources.jar`, `-javadoc.jar`, and `.pom` to `~/.m2/repository/io/github/muratkeremozcan/playwright-utils/0.1.0-SNAPSHOT/` |
| E11-REQ-02 | `playwright-utils/build.gradle:107`, `playwright-utils/build.gradle:133` | `./gradlew :playwright-utils:verifyPom`, `ReadmeConsumerTest.doesNotPullOptionalLibrariesOntoClasspath`, `ReadmeConsumerTest.coreFeaturesWorkWithoutOptionalLibraries` | POM marks `playwright` and `jackson-databind` as compile-required, and `junit-jupiter-api`, `json-schema-validator`, `jackson-dataformat-yaml`, `poi-ooxml`, `pdfbox`, `commons-csv` as `<optional>true</optional>`. Core features pass in `consumer-test/` without any optional library on the classpath |
| E11-REQ-03 | `playwright-utils/src/main/java/io/github/muratkeremozcan/playwrightutils/files/FileSource.java:64`, `SchemaValidator.java:122`, `SchemaSources.java:53`, `consumer-test/src/test/java/com/example/consumer/ReadmeConsumerTest.java:183` | `./gradlew :playwright-utils:test --rerun-tasks` (`OptionalLibrariesTest`, `MissingLibraryTest`, `ApiResponseWithoutSchemaLibraryTest`), `make test-consumer` (`ReadmeConsumerTest.namesMissingOptionalLibraryWhenFeatureIsCalled`, `runsPlainJavaReadmeExample`) | All five missing optional libraries throw unchecked exceptions naming the Maven coordinate to add, proven in unit tests and in the standalone consumer project |
| E11-REQ-04 | `consumer-test/settings.gradle:1`, `consumer-test/build.gradle:1`, `consumer-test/src/test/java/com/example/consumer/ReadmeConsumerTest.java:51`, `.github/workflows/consumer.yml:1`, `Makefile:73` | `make test-consumer`; negative check removing `com.microsoft.playwright:playwright` from `~/.m2/.../playwright-utils-0.1.0-SNAPSHOT.pom` | 5/5 consumer tests pass against `mavenLocal()`; broken POM fails `consumer-test` compilation (`package com.microsoft.playwright does not exist`). GitHub Actions execution of `.github/workflows/consumer.yml` on `ubuntu-latest`: `NOT VERIFIED` (no remote repo yet) |
| E11-REQ-05 | `playwright-utils/build.gradle:175`, `playwright-utils/build.gradle:395` | `./gradlew :playwright-utils:compileDocExamples --rerun-tasks`; negative check with `docs/_tmp_broken_example.md` calling `req.nonExistentMethod()` | All 56 Java blocks across `README.md` (3) and `docs/*.md` (53) compile cleanly; broken example fails `:playwright-utils:compileDocExamples` (`cannot find symbol: method nonExistentMethod()`) |
| E11-REQ-06 | `README.md:149` | Manual inspection against `contracts.md` and `../playwright-utils/package.json` | All 11 TypeScript exports (`api-request`, `api-request/schema-validation`, `recurse`, `log`, `auth-session`, `webhook`, `file-utils`, `burn-in`, `intercept-network-call`, `network-recorder`, `network-error-monitor`) mapped to their Java package or omission reason |
| INV-2 | No Java written in `sample-app/backend/` or `playwright-tests/` | `git status --short` | Only `playwright-utils/build.gradle`, `Makefile`, `README.md`, `consumer-test/`, `.github/workflows/consumer.yml`, and this result file changed |
| INV-3 | All checks run without a running backend | `make precommit && make build && make test-consumer` | Exit 0 without backend running; 752 library tests and 5 consumer tests pass |
| INV-4 | Files match Story 11.1 ownership in `contracts.md` | `git diff --stat 5e5c03791188ead24949fabafa6dcbf553e128e9` | No other story's packages or docs edited |
| INV-6 | Full quality gate | `make fix && make precommit && ./gradlew :playwright-utils:test --rerun-tasks && make build && make test-consumer` | Exit 0 for all commands; 752 passed, 0 failed, 0 skipped in `:playwright-utils:test`; 5 passed, 0 failed, 0 skipped in `consumer-test` |

Unverified items:

- GitHub Actions run of `.github/workflows/consumer.yml` on `ubuntu-latest`: `NOT VERIFIED` until a GitHub remote exists.
- Maven CLI (`mvn test`) consumption of the `README.md` XML snippet: `NOT VERIFIED` (Gradle POM resolution with `.module` metadata disabled is verified).

## Rulings

- Ruling: Disable Gradle Module Metadata (`GenerateModuleMetadata`) in `playwright-utils/build.gradle` - keeps `make publish-local` to the four Maven artifacts and forces Gradle consumers to resolve the same `.pom` file that Maven consumers read, so any POM defect breaks `consumer-test` - cost if wrong: re-enable one task.
- Ruling: Emit `junit-jupiter-api` (`compileOnly`) as `<optional>true</optional>` in the POM alongside the five optional feature libraries - keeps plain Java consumers free of transitive JUnit dependencies while accurately documenting the compile-only JUnit integration - cost if wrong: remove `configurations.compileOnly` from the POM loop.
- Ruling: Keep `consumer-test/` outside `settings.gradle` with only `playwright-utils`, JUnit 6, and JDK `HttpServer` - guarantees no project substitution and no third-party test library masking a missing transitive dependency in the POM - cost if wrong: add WireMock if future consumer checks need stubbing.

## Review

- Level: `medium` (independent two-pass host subagent reviewer on the session model; no separate external reviewer target configured).
- Verdict: Clean on all high/medium criteria and all six requirements. Three low-severity findings, all confirmed and fixed in one pass:
  1. Fixed `extractDocExamples` fence regex in `playwright-utils/build.gradle` to require whitespace or end-of-line after `java` so `javascript` fences are not treated as Java, and removed unused `topTypeDeclPattern`.
  2. Fixed `extractDocExamples` to fail fast if two top-level blocks in the same Markdown file generate the same `.java` filename instead of silently overwriting the first.
  3. Fixed `verifyPom` to verify `compile` scope on POM dependencies, and added transitive `JsonNode` + chained `ApiResponse.validateSchema` checks in `ReadmeConsumerTest`.
- Rejected findings: none.
- Coverage gaps: none (all changed files, callers, docs, workflows, and generated artifacts verified).
- Codex Security: skipped at Murat's request.

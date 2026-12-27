---
title: "One command builds and checks every module"
ticket: 1
status: in-progress
interactive: true
review: "medium"
baseline_revision: "835d24b4daaecbec5925c5519fb890f79d02cda4"
---

# Result: one command builds and checks every module

## Verification & AC Proof

CLI checks ran in fresh clones of the repo. Checks that needed Java in `sample-app/backend` or `playwright-tests` used throwaway classes in those clones.

| ID | Implementation | Executed test or command | Observed result |
| --- | --- | --- | --- |
| E01-REQ-01 | `settings.gradle` | `./gradlew projects` | `:backend`, `:playwright-tests`, `:playwright-utils` |
| E01-REQ-02 | `Makefile` | `make -n` for all 19 targets | No target missing |
| E01-REQ-03 | `Makefile`, `sample-app/backend/src/main/resources/application.yml` | `make -n dev`; `make dev`, `health`, `stop`, `start` with a throwaway main class | Runs `:backend:bootRun`; answers on 3001; stops |
| E01-REQ-04 | `build.gradle`, task `checkFormat` | `make format` on a misformatted `ConsoleLogger.java` | Exit 2, file named |
| E01-REQ-05 | `build.gradle`, `config/pmd/`, `config/spotbugs/` | `./gradlew lint` with an unused private field | Exit 1, `UnusedPrivateField` |
| E01-REQ-06 | `config/checkstyle/google_checks.xml` | `./gradlew lint --offline --rerun-tasks` | Exit 0 |
| E01-REQ-07 | `.githooks/pre-commit`, `scripts/setup-hooks.sh` | Commit with a failing test; commit with a misformatted file, twice, then staged again | Blocked; blocked twice, then accepted |
| E01-REQ-08 | `build.gradle`, toolchain 21 | `javap -v` with JDK 23 as default | Major version 65 |
| E01-REQ-09 | `gradle/libs.versions.toml` | Read the file; compile all modules | Every entry pinned directly or by the pinned Spring Boot platform |
| E01-REQ-10 | `internal/Loggers.java`, `internal/ConsoleLogger.java` | `LoggersTest` | 3 passed |
| E01-REQ-11 | `internal/PlaywrightRuntime.java` | `PlaywrightRuntimeTest.givesParallelTestClassesTheirOwnInstanceAndClosesBoth` | Passed |
| E01-REQ-12 | `PlaywrightRuntime.resolveBaseUrl` | `PlaywrightRuntimeTest`, three resolution tests | Passed |
| E01-REQ-13 | `PlaywrightRuntime.create`, `build.gradle` | `:playwright-utils:test --rerun` with an empty home folder | 9 passed, no `ms-playwright` folder |
| E01-REQ-14 | `sample-app/backend/src/main/resources/static/files` | `shasum` against the TypeScript files | Five files, same checksums |
| INV-2 | Two modules hold build files and resources only | `git ls-files '*.java'` | Java only in `playwright-utils` |
| INV-3 | `scripts/run-tests.sh`, task `preCommit` | `make test`, `make precommit` with no backend | Exit 0 |
| INV-6 | `Makefile` | `make precommit` | Exit 0 |

## Rulings

- The backend's Gradle path is `:backend`, and its folder is `sample-app/backend`. A nested path would create a fourth, empty module.
- JUnit is 6.1.3, the newest stable version and the one Spring Boot 4.2 uses. The library compiles against the same `org.junit.jupiter` extension API that JUnit 5 has.
- `make precommit` compiles `playwright-tests` and leaves its run to `make test-e2e`, because that suite needs the backend.
- `PlaywrightRuntime.newRequestContext()` exists beside the per-thread context. The per-thread context keeps cookies between tests, so an extension that injects a request utility needs a fresh context per test.
- PMD rule `ApiOnly` enforces INV-1.
- Installed agent tooling (`.agents/`, `.claude/`, `_bmad/`) is ignored; `skills-lock.json` is tracked.
- H2 is the backend's in-memory database, because Spring Data JPA needs one to start.

## Review

Medium review by one independent reviewer. Two findings, both confirmed and fixed:

- The hook accepted a second commit attempt that still held unformatted staged Java.
- `make start` used the default `java`, which could be older than 21.

Codex Security scan: NOT RUN. The Codex CLI shell host timed out on every command, so this change has no security scan result.

# Repository Guidelines

A Java library for API end-to-end tests with Playwright and JUnit, plus a sample backend and a suite that uses the library against it.

## Hand-written code

**Agents write no Java in `sample-app/backend` or `playwright-tests`.** The maintainer writes that code by hand. This covers new files, edits, generated code, and rewrites by a tool.

When a task seems to need Java there, stop and describe the change so the maintainer can make it. Reading, compiling and running both modules is fine.

## Modules

| Path | Holds | Java written by |
| --- | --- | --- |
| `playwright-utils/` | The library and its unit tests | Agents and the maintainer |
| `sample-app/backend/` | Spring Boot movie API on port 3001, Gradle path `:backend` | The maintainer |
| `playwright-tests/` | Playwright Java suite that uses the library | The maintainer |

Lint and formatting rules live in `config/`. Dependency versions live in `gradle/libs.versions.toml`.

## Commands

- `./scripts/setup-hooks.sh`: install the Git hook, once per clone.
- `make fix`: format, then lint.
- `make precommit`: every check that needs no running backend. Run it before you call a task done.
- `make test-lib`: library tests only. For one class: `./gradlew :playwright-utils:test --tests '*LoggersTest'`.
- `./gradlew :playwright-utils:dockerTest`: library tests tagged `docker`, which start containers.
- `make dev`, then `make test-e2e` in a second terminal: the end-to-end suite against the backend.

`README.md` lists the rest.

## Library rules

- The library covers APIs only. It uses no Playwright `Page`, `BrowserContext` or `Browser`.
- Library tests pass without the sample backend and without a browser download.
- Library code works when JUnit runs tests in parallel. Playwright Java objects are not thread-safe; get them from `internal.PlaywrightRuntime`.
- `internal` is private to the library. Public types never expose it, and features log only through `internal.Loggers.get()`.
- Libraries in the `optional` bundle are compile-only for users. Touch them only when the feature that needs them is called.
- Public types and methods have Javadoc. A change in behavior updates that feature's page in `docs/`.

## Style

- Java 21, Google Java Format, 100 columns. `make format-fix` applies it.
- Checkstyle, PMD and SpotBugs block. Fix the cause. When a rule is wrong for one place, use `@SuppressWarnings` on the smallest scope and state the reason.
- Comments explain why, briefly.

## Tests

- JUnit, AssertJ and WireMock. Name classes `<ClassName>Test`, in the same package as the code.
- Keep tests fast and deterministic, without fixed sleeps.
- Fix a flaky test before you open a pull request.

## Commits and pull requests

- Use Conventional Commits: `feat:`, `fix:`, `docs:`, `build:`, `ci:`.
- The hook runs `make fix` and `make precommit`. Do not skip it with `--no-verify`.
- Every pull request runs formatting, lint, build, unit tests and a secret scan. The end-to-end suite runs once `playwright-tests` has tests. Failed runs keep their reports as artifacts.
- Never commit secrets. The scan reads every commit, so deleting a secret in a later commit does not clear it: rotate it and rewrite the branch.

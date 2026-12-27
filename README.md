# playwright-utils-java

A Java version of [playwright-utils](https://github.com/seontechnologies/playwright-utils) for API end-to-end tests with Playwright and JUnit. It is under construction and has no release yet.

## Modules

| Path | Holds |
| --- | --- |
| `playwright-utils/` | The library and its unit tests |
| `sample-app/backend/` | A Spring Boot movie API on port 3001 |
| `playwright-tests/` | A Playwright Java suite that uses the library against the backend |

## Setup

You need JDK 21. Gradle comes with the wrapper and finds JDK 21 even when another JDK is the default.

```bash
./scripts/setup-hooks.sh   # once per clone
make build
make test
```

The hook runs `make fix` and `make precommit` before each commit.

## Commands

```bash
# Backend
make dev            # start the backend on port 3001
make start          # start it from the built JAR
make stop           # stop it
make health         # call it
make package        # build the JAR

# Build and test
make build          # compile and check every module, without tests
make test           # library and backend tests
make test-lib       # library tests only
make test-e2e       # playwright-tests against a running backend
make clean          # delete build output

# Code quality
make precommit      # every check, without changing files
make fix            # format, then lint
make format         # check formatting
make format-fix     # format
make lint           # Checkstyle, PMD and SpotBugs
make lint-verbose   # lint and open the reports
make lint-fix       # same as fix
make spotbugs       # SpotBugs with its reports
make pmd            # PMD with its reports
```

`make test-e2e` uses `BASE_URL`, or `http://localhost:3001` when it is not set. The JUnit parameter `playwright-utils.base-url` wins over `BASE_URL`.

Library tests tagged `docker` start containers. They run with `./gradlew :playwright-utils:dockerTest`.

## Utilities

| Utility | Docs |
| --- | --- |
| Log | [docs/log.md](docs/log.md) |
| API request | [docs/api-request.md](docs/api-request.md) |
| Schema validation | [docs/schema-validation.md](docs/schema-validation.md) |
| Recurse | [docs/recurse.md](docs/recurse.md) |
| Webhook | [docs/webhook.md](docs/webhook.md) |
| Auth session | [docs/auth-session.md](docs/auth-session.md) |
| File utils | [docs/file-utils.md](docs/file-utils.md) |
| Burn-in | [docs/burn-in.md](docs/burn-in.md) |

## License

[Apache-2.0](LICENSE). [NOTICE](NOTICE) credits the TypeScript library.

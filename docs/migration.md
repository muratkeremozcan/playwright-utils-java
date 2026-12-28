# Migration from TypeScript

`playwright-utils-java` ports the API-focused utilities of [`@seontechnologies/playwright-utils`](https://github.com/seontechnologies/playwright-utils) to Playwright Java and JUnit 6.

## Utility mapping

| TypeScript (`@seontechnologies/playwright-utils`) | Java (`playwrightutils.*`) | Notes |
| --- | --- | --- |
| `api-request` | [`api`](/api-request) | In. UI mode is omitted because it draws on a browser page |
| `api-request/schema-validation` | [`schema`](/schema-validation) | In for JSON Schema and OpenAPI. Zod is TypeScript-specific |
| `recurse` | [`recurse`](/recurse) | In. Split into `recurse` (predicate) and `recurseUntilAsserted` |
| `log` | [`log`](/log) | In. Synchronous API with `LogExtension` for per-test files |
| `auth-session` | [`auth`](/auth-session) | In for tokens. Browser context and page helpers are omitted |
| `webhook` | [`webhook`](/webhook) | In. WireMock, MockServer, Mockoon, and custom providers |
| `file-utils` | [`files`](/file-utils) | Readers in. `handleDownload` is omitted because it waits on a browser page |
| `burn-in` | [`burnin`](/burn-in) | In. Analyzes compiled classes and repeats affected Gradle tests |
| `intercept-network-call` | Omitted | UI only: intercepts browser traffic |
| `network-recorder` | Omitted | UI only: records and replays browser traffic as HAR |
| `network-error-monitor` | Omitted | UI only: listens to a browser page's responses |

## Structural differences

- **Fixtures become JUnit extensions.** Instead of `mergeTests()`, compose `@ExtendWith({LogExtension.class, ApiRequestExtension.class, ...})` on one custom annotation.
- **Synchronous calls.** Playwright Java is synchronous, so there is no `async`/`await`.
- **Immutable builders and `Duration`.** Options use builders with `java.time.Duration` instead of millisecond numbers.
- **Unchecked exceptions.** TypeScript `*Error` classes map to unchecked `*Exception` classes.
- **Thread safety.** Playwright Java objects are not thread-safe; the JUnit extensions isolate contexts per thread and per test so parallel execution works out of the box.

Each utility's docs page ends with a detailed table of differences from TypeScript.

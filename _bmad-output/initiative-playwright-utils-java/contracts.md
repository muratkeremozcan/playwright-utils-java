# Shared contracts

What parallel stories agree on before they start. Story 1.1 creates everything listed here. Change this file before changing a shared seam in code.

## Modules

| Path | Holds | Java written by |
| --- | --- | --- |
| `playwright-utils/` | The library and its unit tests | LLM |
| `sample-app/backend/` | Spring Boot movie API, port 3001 | Murat |
| `playwright-tests/` | Playwright Java suite that uses the library | Murat |

Story 1.1 creates the build files, resources and folders of all three. In Murat's two modules it adds no Java.

## Ownership

Group id: `io.github.muratkeremozcan`. Base package: `io.github.muratkeremozcan.playwrightutils`. A story edits only its own row, plus tests in the same package.

| Package | Docs page | Stories |
| --- | --- | --- |
| `internal` | none | 1.1 |
| `log` | `docs/log.md` | 2.1 |
| `api` | `docs/api-request.md` | 3.1, 3.2; 4.2 adds only `validateSchema` to `ApiResponse` |
| `schema` | `docs/schema-validation.md` | 4.1, 4.2 |
| `recurse` | `docs/recurse.md` | 5.1 |
| `webhook` | `docs/webhook.md` | 5.2, 5.3 |
| `auth` | `docs/auth-session.md` | 6.1, 6.2 |
| `files` | `docs/file-utils.md` | 7.1 |
| `burnin` | `docs/burn-in.md` | 8.1, 8.2 |

Shared files have one owner: root build files, version catalog, `Makefile`, `config/` and README belong to 1.1. The PR workflow and AGENTS.md belong to 1.2. Story 8.2 adds its own workflow, Make target and config file. Story 11.1 finishes the README, adds `make publish-local` with the publishing settings in `playwright-utils/build.gradle`, and adds its own consumer project and workflow file.

## Dependencies declared in 1.1

- Required: Playwright Java, Jackson, JUnit Jupiter API (compile-only).
- Optional: networknt JSON Schema validator, YAML support for Jackson, Apache POI, PDFBox, Commons CSV.
- Library tests: JUnit Jupiter, AssertJ, WireMock, Testcontainers.
- Backend: Spring Boot web, validation, data, Spring Kafka, springdoc-openapi.

Use the newest stable version of each at the time 1.1 runs, pinned in `gradle/libs.versions.toml`.

## Make targets

The practice repo's targets keep their names and meaning: `dev`, `start`, `stop`, `health`, `build`, `test`, `package`, `clean`, `format`, `format-fix`, `lint`, `lint-verbose`, `lint-fix`, `fix`, `spotbugs`, `pmd`, `precommit`. Two are new in 1.1: `test-lib` runs the library's unit tests, and `test-e2e` runs `playwright-tests` against a running backend.

## Seams

- **Logger:** `internal.Loggers.get()` returns a console logger until `log` registers its own. Features log only through this seam, so none of them waits for 2.1.
- **Request context:** `internal.PlaywrightRuntime` gives each thread its own `Playwright` and `APIRequestContext`, and closes them when the JUnit run ends. Playwright Java objects are not thread-safe. Extensions that inject a request utility give each test a fresh context from the thread's Playwright, through `newRequestContext()`, so cookies never leak between tests.
- **Extensions:** each feature ships its own JUnit extension. There is no combined extension; users compose the ones they need in one annotation, as `mergeTests` does in TypeScript.
- **Plain use:** every feature also works without JUnit, by passing an `APIRequestContext` or plain values.
- **Exceptions:** unchecked, named like the TypeScript errors with `Exception` in place of `Error`.
- **Options:** immutable, built with builders. Durations use `java.time.Duration`.

## Target feel

Names may be refined by the owning story; the reading order should not change.

```java
@MovieApiTest // composed by the user from ApiRequestExtension, AuthSessionExtension, ...
class MovieTest {

  @Test
  void createsMovie(ApiRequest apiRequest, @AuthToken String token) {
    var response =
        apiRequest
            .post("/movies")
            .header("Cookie", "app-jwt=" + token)
            .body(movie)
            .send(CreateMovieResponse.class)
            .validateSchema("openapi.yml", at("/movies", "POST", 200).strict());

    assertThat(response.status()).isEqualTo(200);
    assertThat(response.body().data().name()).isEqualTo(movie.name());
  }

  @Test
  void waitsForEvent() {
    log.step("Wait for the created event");
    recurse(() -> readEvents(movieId), events -> events.size() == 1);
    recurseUntilAsserted(() -> readEvents(movieId), events -> assertThat(events).hasSize(1));
  }
}
```

## TypeScript utilities and where they went

| TypeScript | Java | Reason |
| --- | --- | --- |
| `api-request` | `api` | In. UI mode is out: it draws on a browser page |
| `api-request/schema-validation` | `schema` | In, without Zod |
| `recurse` | `recurse` | In |
| `log` | `log` | In |
| `auth-session` | `auth` | In for tokens. Browser context and page helpers are out |
| `webhook` | `webhook` | In |
| `file-utils` | `files` | Readers in. `handleDownload` is out: it waits on a page |
| `burn-in` | `burnin` | In |
| `intercept-network-call` | none | UI only: intercepts browser traffic |
| `network-recorder` | none | UI only: records and replays browser traffic as HAR |
| `network-error-monitor` | none | UI only: listens to a browser page's responses |

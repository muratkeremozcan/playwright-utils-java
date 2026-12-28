# playwright-utils-java

API end-to-end test utilities for Playwright Java and JUnit 6, ported from [playwright-utils](https://github.com/seontechnologies/playwright-utils).

**[Read the full documentation](https://muratkeremozcan.github.io/playwright-utils-java/)** or browse the [docs folder](./docs).

The library covers API tests only. It uses no Playwright `Page`, `BrowserContext` or `Browser`, needs no browser download, and works when JUnit runs tests in parallel.

## Why use Playwright?

Keep JUnit as your test runner.
Use Playwright for browser and API tests, with Playwright Utils for API checks and shared setup through JUnit extensions.

- Reproduce a browser failure against a running app with Playwright MCP or Playwright CLI.
  An agent can follow the steps and inspect the page, console and requests. [Playwright MCP](https://github.com/microsoft/playwright-mcp) · [Playwright CLI](https://github.com/microsoft/playwright-cli)
- Save screenshots and traces from failed browser tests in CI.
  Step through the recorded actions in Trace Viewer and inspect the captured page states and network calls. [Trace Viewer](https://playwright.dev/java/docs/trace-viewer) · [CI setup](https://playwright.dev/java/docs/ci)
- Create test data through the API, exercise the browser, then check what the server saved.
  Use the browser context’s request client when both sides need the same cookies.
  Use a standalone request context for API-only checks. [API testing](https://playwright.dev/java/docs/api-testing)
- Give each browser test its own context and let Playwright wait for elements to be ready.
  Run critical flows on Chromium, Firefox and WebKit. [Auto-waiting](https://playwright.dev/java/docs/actionability) · [Browsers](https://playwright.dev/java/docs/browsers)
- See which response field broke the contract with strict OpenAPI validation.
  Follow the request in per-test logs.
  Poll for a state change or wait for a matching webhook.
  With Playwright 1.60 or later, you can enable HTTP tracing on a standalone request context. [Schema validation](docs/schema-validation.md) · [Logging](docs/log.md) · [API tracing](https://playwright.dev/java/docs/api/class-apirequestcontext#api-request-context-tracing)
- Run burn-in alongside your regular suite in CI.
  It repeats tests affected by a Git change and fails the check if any repetition fails. [Burn-in](docs/burn-in.md)

## One pattern, two ways to use

Every utility works as plain Java code or through a JUnit extension.

Plain Java with an explicit `APIRequestContext`:

```java
import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.Playwright;
import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import io.github.muratkeremozcan.playwrightutils.api.ApiResponse;

class PlainApiExample {

  record Movie(int id, String name) {}

  void fetchMovie() {
    try (Playwright playwright = Playwright.create()) {
      APIRequestContext context = playwright.request().newContext();
      ApiRequest apiRequest = new ApiRequest(context, "http://localhost:3001");

      ApiResponse<Movie> response = apiRequest.get("/movies/1").send(Movie.class);
      System.out.println(response.status() + " " + response.body().name());
    }
  }
}
```

JUnit 6 test with injected `ApiRequest`, logging and polling:

```java
import static io.github.muratkeremozcan.playwrightutils.log.Log.log;
import static io.github.muratkeremozcan.playwrightutils.recurse.Recurse.recurse;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import io.github.muratkeremozcan.playwrightutils.api.ApiRequestExtension;
import io.github.muratkeremozcan.playwrightutils.api.ApiResponse;
import io.github.muratkeremozcan.playwrightutils.log.LogExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith({LogExtension.class, ApiRequestExtension.class})
class MovieApiTest {

  record NewMovie(String name, int year) {}

  record Movie(int id, String name, int year) {}

  @Test
  void createsAndFetchesMovie(ApiRequest apiRequest) {
    ApiResponse<Movie> created =
        log.step(
            "Create a movie",
            () -> apiRequest.post("/movies").body(new NewMovie("Inception", 2010)).send(Movie.class));

    assertEquals(201, created.status());
    assertEquals("Inception", created.body().name());

    ApiResponse<Movie> fetched =
        recurse(
            () -> apiRequest.get("/movies/" + created.body().id()).send(Movie.class),
            response -> response.status() == 200);

    assertEquals(2010, fetched.body().year());
  }
}
```

Compose extensions into one annotation when several test classes share the same setup:

```java
import io.github.muratkeremozcan.playwrightutils.api.ApiRequestExtension;
import io.github.muratkeremozcan.playwrightutils.auth.AuthSessionExtension;
import io.github.muratkeremozcan.playwrightutils.log.LogExtension;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.extension.ExtendWith;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ExtendWith({LogExtension.class, ApiRequestExtension.class, AuthSessionExtension.class})
@interface ApiSuiteTest {}
```

Put `LogExtension` first so log lines from the other utilities land in the test's own log file.

## Installation

Requires JDK 21. Published on Maven Central and GitHub Packages.

Gradle (Groovy DSL):

```groovy
repositories {
  mavenCentral()
}

dependencies {
  testImplementation 'io.github.muratkeremozcan:playwright-utils:0.1.0'
  testImplementation 'org.junit.jupiter:junit-jupiter:6.1.3'
  testRuntimeOnly 'org.junit.platform:junit-platform-launcher'
}

tasks.named('test') {
  useJUnitPlatform()
  // API tests need no browser binary.
  environment 'PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD', '1'
}
```

Maven:

```xml
<dependency>
  <groupId>io.github.muratkeremozcan</groupId>
  <artifactId>playwright-utils</artifactId>
  <version>0.1.0</version>
  <scope>test</scope>
</dependency>
```

For GitHub Packages, add `https://maven.pkg.github.com/muratkeremozcan/playwright-utils-java` as a Maven repository with your GitHub credentials. To test a local checkout instead, run `make publish-local`, add `mavenLocal()`, and use `0.1.0-SNAPSHOT`.

The library pulls in Playwright Java and Jackson Databind transitively. JUnit Jupiter is optional on the classpath so plain Java callers need no test framework.

Set the API base URL through the JUnit configuration parameter `playwright-utils.base-url` or the environment variable `BASE_URL`. The JUnit parameter wins over `BASE_URL`.

### Optional dependencies

Schema validation and file readers use optional dependencies so projects without them stay lean. Add only the libraries for the features you call:

| Feature | Dependency to add |
| --- | --- |
| JSON Schema and OpenAPI validation | `com.networknt:json-schema-validator:3.0.9` |
| YAML schema and OpenAPI files | `tools.jackson.dataformat:jackson-dataformat-yaml:3.3.1` |
| CSV files | `org.apache.commons:commons-csv:1.14.1` |
| Excel (`.xlsx`) files | `org.apache.poi:poi-ooxml:6.0.1` |
| PDF files | `org.apache.pdfbox:pdfbox:3.0.8` |

ZIP archives need no extra dependency. Calling a feature whose optional library is absent throws an unchecked exception naming the Maven coordinate to add.

## Utilities

Base package: `io.github.muratkeremozcan.playwrightutils`.

| Utility | Package | Purpose | Docs |
| --- | --- | --- | --- |
| API request | `api` | Typed HTTP requests, generated operations and automatic retries | [docs/api-request.md](docs/api-request.md) |
| Schema validation | `schema` | JSON Schema, OpenAPI 2.0/3.0/3.1 and shape checks | [docs/schema-validation.md](docs/schema-validation.md) |
| Recurse | `recurse` | Polling for async outcomes without sleeps | [docs/recurse.md](docs/recurse.md) |
| Log | `log` | Leveled console logs, timed steps and per-test log files | [docs/log.md](docs/log.md) |
| Auth session | `auth` | Per-user token caching on disk, safe across threads and processes | [docs/auth-session.md](docs/auth-session.md) |
| Webhook | `webhook` | Typed webhook waits on WireMock, MockServer, Mockoon or custom servers | [docs/webhook.md](docs/webhook.md) |
| File utils | `files` | CSV, Excel, PDF and ZIP readers | [docs/file-utils.md](docs/file-utils.md) |
| Burn-in | `burnin` | Git-diff test selection and repetition locally or in CI | [docs/burn-in.md](docs/burn-in.md) |

## Migration from TypeScript

Every export in `@seontechnologies/playwright-utils` maps here:

| TypeScript (`@seontechnologies/playwright-utils`) | Java (`playwrightutils.*`) | Notes |
| --- | --- | --- |
| `api-request` | `api` | In. UI mode is omitted because it draws on a browser page |
| `api-request/schema-validation` | `schema` | In for JSON Schema and OpenAPI. Zod is TypeScript-specific |
| `recurse` | `recurse` | In. Split into `recurse` (predicate) and `recurseUntilAsserted` |
| `log` | `log` | In. Synchronous API with `LogExtension` for per-test files |
| `auth-session` | `auth` | In for tokens. Browser context and page helpers are omitted |
| `webhook` | `webhook` | In. WireMock, MockServer, Mockoon and custom providers |
| `file-utils` | `files` | Readers in. `handleDownload` is omitted because it waits on a browser page |
| `burn-in` | `burnin` | In. Analyzes compiled classes and repeats affected Gradle tests |
| `intercept-network-call` | Omitted | UI only: intercepts browser traffic |
| `network-recorder` | Omitted | UI only: records and replays browser traffic as HAR |
| `network-error-monitor` | Omitted | UI only: listens to a browser page's responses |

Each docs page ends with a detailed table of differences from the TypeScript utility.

## Development

### Modules

| Path | Holds |
| --- | --- |
| `playwright-utils/` | The library and its unit tests |
| `sample-app/backend/` | A Spring Boot movie API on port 3001 |
| `playwright-tests/` | A Playwright Java suite that uses the library against the backend |
| `consumer-test/` | Standalone Gradle project that tests the locally published artifact |

### Setup

You need JDK 21. Gradle comes with the wrapper and finds JDK 21 even when another JDK is the default.

```bash
./scripts/setup-hooks.sh   # once per clone
make build
make test
```

The hook runs `make fix` and `make precommit` before each commit.

### Commands

```bash
# Backend
make dev            # start the backend on port 3001
make start          # start it from the built JAR
make stop           # stop it
make health         # call it
make package        # build the JAR

# Build and test
make build          # compile, check POM and doc examples, lint without unit tests
make test           # library and backend tests
make test-lib       # library tests only
make test-e2e       # playwright-tests against a running backend
make burn-in        # repeat tests affected by changes against main
make clean          # delete build output

# Publish and consumer check
make publish-local  # publish jar, sources, javadoc and POM to mavenLocal()
make test-consumer  # publish locally and run consumer-test/ against mavenLocal()

# Code quality
make precommit      # every check that needs no running backend
make fix            # format, then lint
make format         # check formatting
make format-fix     # format
make lint           # Checkstyle, PMD and SpotBugs
make lint-verbose   # lint and open the reports
make lint-fix       # same as fix
make spotbugs       # SpotBugs with its reports
make pmd            # PMD with its reports
```

Library tests tagged `docker` start containers. They run with `./gradlew :playwright-utils:dockerTest`.

## License

[Apache-2.0](LICENSE). [NOTICE](NOTICE) credits the TypeScript library.

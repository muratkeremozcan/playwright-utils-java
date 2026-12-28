---
layout: home

hero:
  name: Playwright Utils Java
  text: API end-to-end test utilities for Playwright Java and JUnit 6
  tagline: Run API tests without a browser. Inspect recorded HTTP calls from local runs or CI, and repeat affected tests with burn-in.
  image:
    src: /logo.svg
    alt: Playwright Utils Java
  actions:
    - theme: brand
      text: Get Started
      link: /installation
    - theme: alt
      text: Why use Playwright?
      link: /#why-use-playwright
    - theme: alt
      text: View on GitHub
      link: https://github.com/muratkeremozcan/playwright-utils-java

features:
  - icon: 🔌
    title: API Request
    details: Typed HTTP client with generated operations, nested query parameters, and automatic retries.
    link: /api-request
  - icon: ✅
    title: Schema Validation
    details: JSON Schema and OpenAPI 2.0/3.0/3.1 contract checks with strict mode and value shapes.
    link: /schema-validation
  - icon: 🔐
    title: Auth Session
    details: Per-user token caching on disk, safe across parallel JUnit threads and processes.
    link: /auth-session
  - icon: 🔄
    title: Recurse (Polling)
    details: Poll for async outcomes and assertions without fixed sleeps.
    link: /recurse
  - icon: 📝
    title: Logging
    details: Leveled console output, timed steps, and per-test log files via LogExtension.
    link: /log
  - icon: 🪝
    title: Webhook Testing
    details: Typed webhook waits on WireMock, MockServer, Mockoon, or custom providers.
    link: /webhook
  - icon: 📁
    title: File Utils
    details: Read and assert on downloaded CSV, Excel (.xlsx), PDF, and ZIP files.
    link: /file-utils
  - icon: 🔥
    title: Burn-in Testing
    details: Git-diff class-dependency analysis to select and repeat affected Gradle tests in CI.
    link: /burn-in
---

## Why use Playwright?

`APIRequestContext` sends HTTP requests directly from your JUnit tests.
The API tests run without downloading a browser.

- Record HTTP requests and responses with request tracing and snapshots enabled in Playwright 1.60 or later.
  Save `trace.zip` with the logs and test report when CI fails, then open it in Trace Viewer to inspect the run. [API tracing](https://playwright.dev/java/docs/api/class-apirequestcontext#api-request-context-tracing) · [Trace Viewer](https://playwright.dev/java/docs/trace-viewer)
- The browser displays the trace or HTML report.
  An agent can inspect that evidence and capture screenshots with Playwright MCP or CLI. [Playwright MCP](https://github.com/microsoft/playwright-mcp) · [Playwright CLI](https://github.com/microsoft/playwright-cli)
- Use Playwright Utils for typed requests, strict OpenAPI checks, reusable logins and bounded waits for state changes or webhooks.
  Burn-in repeats tests affected by a Git change and fails if any repetition fails. [Burn-in](./burn-in.md)

## One Pattern, Two Ways to Use

Every utility works as plain Java code or through a JUnit 6 extension.

```java
import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.Playwright;
import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import io.github.muratkeremozcan.playwrightutils.api.ApiResponse;

class PlainExample {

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
class MovieExampleTest {

  record NewMovie(String name, int year) {}

  record Movie(int id, String name, int year) {}

  @Test
  void createsAndFetchesMovie(ApiRequest apiRequest) {
    ApiResponse<Movie> created =
        log.step(
            "Create a movie",
            () ->
                apiRequest.post("/movies").body(new NewMovie("Inception", 2010)).send(Movie.class));

    assertEquals(201, created.status());

    ApiResponse<Movie> fetched =
        recurse(
            () -> apiRequest.get("/movies/" + created.body().id()).send(Movie.class),
            response -> response.status() == 200);

    assertEquals(2010, fetched.body().year());
  }
}
```

## Quick Example: Chained Schema Validation

```java
import static io.github.muratkeremozcan.playwrightutils.schema.ValidateSchemaOptions.at;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import io.github.muratkeremozcan.playwrightutils.api.ApiRequestExtension;
import io.github.muratkeremozcan.playwrightutils.auth.AuthSessionExtension;
import io.github.muratkeremozcan.playwrightutils.auth.AuthToken;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith({ApiRequestExtension.class, AuthSessionExtension.class})
class ContractExampleTest {

  record Movie(int id, String name) {}

  record MovieResponse(int status, Movie data) {}

  @Test
  void validatesAgainstOpenApi(ApiRequest apiRequest, @AuthToken String token) {
    var response =
        apiRequest
            .get("/movies/1")
            .header("Cookie", "app-jwt=" + token)
            .send(MovieResponse.class)
            .validateSchema("openapi.yml", at("/movies/{id}", "GET", 200).strict());

    assertEquals(200, response.status());
  }
}
```

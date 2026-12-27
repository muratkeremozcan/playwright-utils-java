# API request

`ApiRequest` sends an HTTP request through Playwright and returns the status with a typed body. It retries transient server errors and connection failures by default.

## Plain use

Pass any Playwright `APIRequestContext` and, if you like, a base URL. You own the context, so you dispose it.

```java
record User(int id, String name) {}

try (Playwright playwright = Playwright.create()) {
  APIRequestContext requestContext = playwright.request().newContext();
  ApiRequest apiRequest = new ApiRequest(requestContext, "https://api.example.com");

  ApiResponse<User> response =
      apiRequest.get("/users/1").header("Authorization", "Bearer token").send(User.class);

  System.out.println(response.status());
  System.out.println(response.body().name());
}
```

Playwright objects are not thread-safe. Use an `ApiRequest` only on the thread that created its request context.

## JUnit use

Register `ApiRequestExtension` and take an `ApiRequest` as a parameter.

```java
@ExtendWith(ApiRequestExtension.class)
class UserTest {

  record NewUser(String name) {}

  record User(int id, String name) {}

  @Test
  void createsUser(ApiRequest apiRequest) {
    ApiResponse<User> response =
        apiRequest.post("/users").body(new NewUser("Ada")).send(User.class);

    assertEquals(201, response.status());
    assertEquals("Ada", response.body().name());
  }
}
```

Each test gets a fresh request context, and the extension disposes it after the test. A login cookie from one test never reaches the next one. Within one test, the constructor, `@BeforeEach`, `@AfterEach` and the test method receive the same instance.

A `@BeforeAll` or `@AfterAll` method receives a separate instance that belongs to the class. With `@TestInstance(PER_CLASS)` the constructor receives that instance too, so take the parameter in the test method when cookies matter or tests run in parallel.

The base URL comes from the JUnit configuration parameter `playwright-utils.base-url`, then from the environment variable `BASE_URL`.

## Requests

Start with `get`, `post`, `put`, `patch`, `delete` or `head`, add options, and finish with `send`.

| Option | Effect | Default |
| --- | --- | --- |
| `baseUrl(url)` | Replaces the configured base URL for this request | The configured base URL |
| `header(name, value)`, `headers(map)` | Sets headers. Names are case-insensitive, and the last value wins | None |
| `query(name, value)`, `query(map)` | Sets query parameters to the text form of each value. Null adds nothing | None |
| `body(value)` | Sends an object as JSON. A string or a byte array is sent unchanged | No body |
| `timeout(duration)` | Limits each attempt. Zero disables the limit, and a negative value keeps the default | Playwright's 30 seconds |
| `retry(config)` | Controls retries | See [Retries](#retries) |
| `logStep(enabled)` | Logs the request as a step | `true` |

Objects are written with Jackson and sent as `application/json`, unless you set a `Content-Type` header. Strings and byte arrays need that header from you.

```java
ApiResponse<JsonNode> response =
    apiRequest
        .get("/search")
        .query("q", "search term")
        .query("page", 1)
        .query("active", true)
        .timeout(Duration.ofSeconds(60))
        .send();
```

### Base URL

The first one that is set wins:

1. `baseUrl(...)` on the request
2. The base URL passed to `ApiRequest`
3. The path as it is, so it must be a full URL unless the request context has its own base URL

The base URL and the path are joined with exactly one slash. A base URL applies to every path, so use `baseUrl(...)` to call another host.

## Responses

| Call | Body type |
| --- | --- |
| `send(User.class)` | `User` |
| `send(new TypeReference<List<User>>() {})` | `List<User>` |
| `send()` | Jackson's `JsonNode` |

```java
List<User> users = apiRequest.get("/users").send(new TypeReference<List<User>>() {}).body();
String health = apiRequest.get("/health").send(String.class).body();
String name = apiRequest.get("/users/1").send().body().get("name").stringValue();
```

The content type decides how the body is read:

- `application/json` and types that end in `+json`, such as `application/problem+json`, are read as JSON.
- `text/*` is read as a string.
- Any other content type gives a null body.

Fields that your type does not have are ignored. A body that is broken or does not fit your type gives a null body and a logged warning, and the status is kept. When an error response has another shape than the success response, read it with `send()` or with its own type.

## Retries

Status codes 500, 502, 503 and 504 are retried up to three times. So are attempts that receive no response, including those that time out. Other status codes, such as every 4xx, return at once. If the last attempt still gives a retryable status, you get that response and can assert on it.

Retries apply to every method. If repeating a `POST` is not safe for your API, turn them off for that call.

```java
ApiResponse<JsonNode> response =
    apiRequest.get("/failing-endpoint").retry(ApiRetryConfig.none()).send();

assertEquals(500, response.status());
```

```java
ApiRetryConfig patient =
    ApiRetryConfig.builder()
        .maxRetries(5)
        .initialDelay(Duration.ofMillis(500))
        .maxDelay(Duration.ofSeconds(10))
        .jitter(false)
        .build();

apiRequest.post("/heavy-operation").body(Map.of("data", "important")).retry(patient).send();
```

| Setting | Meaning | Default |
| --- | --- | --- |
| `maxRetries` | How many times the request is sent again. Zero sends it once | 3 |
| `initialDelay` | Wait before the first retry | 100 ms |
| `backoffMultiplier` | Growth of each wait, at least 1 | 2 |
| `maxDelay` | Longest wait, before jitter | 5 s |
| `jitter` | Varies each wait at random by up to 25 percent | `true` |
| `retryStatusCodes` | Status codes to retry | 500, 502, 503, 504 |

## Errors

`ApiNetworkException` means that no attempt received a response. Its message names the request, the reason and the number of attempts. Its cause is Playwright's error from the last attempt, which is a `TimeoutError` after a timeout.

```java
ApiNetworkException failure =
    assertThrows(
        ApiNetworkException.class,
        () -> apiRequest.get("/slow").timeout(Duration.ofMillis(50)).send());

assertInstanceOf(TimeoutError.class, failure.getCause());
```

The message and the logged warnings leave out request headers. Playwright's own error, the cause, lists them, so a printed stack trace can show tokens and cookies.

`Invalid URL` in the message usually means that no base URL is set.

## Differences from TypeScript

| TypeScript | Java |
| --- | --- |
| `apiRequest({ method, path, ... })` returns a promise | A builder per method, and `send` blocks until the response arrives |
| `configBaseUrl` | Second argument of the `ApiRequest` constructor |
| `params` | `query` |
| `retryConfig`, delays in milliseconds | `retry(ApiRetryConfig)`, delays as `Duration` |
| `testStep` wraps the call in `test.step` | `logStep` logs the call as a step |
| `uiMode`, `page` | Left out, because they draw on a browser page |
| Body types are not checked at run time | Jackson converts the body, and a mismatch gives null with a warning |
| Only `application/json` is JSON | Types that end in `+json` are JSON too |
| With zero retries, a connection failure throws Playwright's error | `ApiNetworkException` in every case |
| `ApiRequestError` is exported and never thrown in practice | Left out |

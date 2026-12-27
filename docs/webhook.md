# Webhook

Waits for the webhooks a test expects. Your application sends them to a mock server, and the library reads them from the server's request journal.

You describe a webhook with a template, wait for it, and get it back with a typed body. If it never arrives, the error shows what you expected and what arrived.

The library has a provider for WireMock and for every server that offers WireMock's `/__admin/requests` API. For other servers, [write your own provider](#other-mock-servers).

## Plain use

```java
record Movie(int id, String name) {}

record MovieEvent(String event, Movie data) {}

try (Playwright playwright = Playwright.create()) {
  ApiRequest apiRequest = new ApiRequest(playwright.request().newContext());
  WebhookProvider provider = new WireMockWebhookProvider(apiRequest, "http://localhost:8080");
  WebhookRegistry registry = new WebhookRegistry(provider);

  // Do what makes your application send the webhook, then wait for it.

  WebhookTemplate<MovieEvent> movieCreated =
      WebhookTemplate.builder("movie.created", MovieEvent.class)
          .matchField("event", "movie.created")
          .matchField("data.id", 7)
          .build();
  ReceivedWebhook<MovieEvent> webhook = registry.waitFor(movieCreated);

  System.out.println(webhook.body().data().name());
  registry.cleanup();
}
```

Create the registry before the action that sends the webhook. See [Only webhooks of this test](#only-webhooks-of-this-test).

Use a registry in one test and on one thread, because Playwright objects are not thread-safe.

## JUnit use

Write a factory that creates the provider, and name it in `@WebhookTest`. Tests then take a `WebhookRegistry` as a parameter.

```java
class MovieWebhooks implements WebhookProviderFactory {

  @Override
  public WebhookProvider create(ApiRequest apiRequest) {
    return new WireMockWebhookProvider(apiRequest, "http://localhost:8080");
  }
}
```

```java
@ExtendWith(ApiRequestExtension.class)
@WebhookTest(provider = MovieWebhooks.class, cleanup = CleanupStrategy.MATCHED_ONLY)
class MovieWebhookTest {

  record NewMovie(String name) {}

  record Movie(int id, String name) {}

  record MovieEvent(String event, Movie data) {}

  @Test
  void sendsWebhookForNewMovie(ApiRequest apiRequest, WebhookRegistry webhooks) {
    Movie movie = apiRequest.post("/movies").body(new NewMovie("Dune")).send(Movie.class).body();

    ReceivedWebhook<MovieEvent> webhook = webhooks.waitFor(movieCreated(movie.id()));

    assertEquals("Dune", webhook.body().data().name());
  }

  private static WebhookTemplate<MovieEvent> movieCreated(int movieId) {
    return WebhookTemplate.builder("movie.created", MovieEvent.class)
        .matchField("event", "movie.created")
        .matchField("data.id", movieId)
        .build();
  }
}
```

Each test gets its own registry, provider and request context. The extension cleans up after the test.

The factory needs a constructor without parameters. The `ApiRequest` it receives has the base URL that `ApiRequestExtension` uses. If the mock server has that same URL, `new WireMockWebhookProvider(apiRequest)` is enough.

`@WebhookTest` also works on an annotation of your own, and nested classes use the one of their outer class. The constructor, `@BeforeEach`, `@AfterEach` and the test method share one registry. A `@BeforeAll` method cannot take one, because a registry belongs to one test.

| Attribute | Default | Meaning |
| --- | --- | --- |
| `provider` | required | The factory class |
| `cleanup` | `FULL_RESET` | See [Cleanup](#cleanup) |
| `timeoutMillis` | 30000 | How long a wait lasts when its template sets no timeout |
| `intervalMillis` | 1000 | The pause between checks when the template sets none |

Without JUnit, pass the same settings as `WebhookRegistryOptions`:

```java
WebhookRegistry registry =
    new WebhookRegistry(
        provider,
        WebhookRegistryOptions.builder()
            .timeout(Duration.ofSeconds(15))
            .interval(Duration.ofMillis(500))
            .cleanup(CleanupStrategy.MATCHED_ONLY)
            .build());
```

## Cleanup

| Strategy | Deletes after each test | Use it when |
| --- | --- | --- |
| `FULL_RESET` (default) | The whole journal | No other test uses the mock server at the same time |
| `MATCHED_ONLY` | The webhooks that `waitFor` and `waitForCount` returned | Tests run in parallel and share the mock server |

**A full reset breaks parallel tests.** It erases every webhook in the journal, including one that another test is still waiting for. That test then times out. Set `cleanup = CleanupStrategy.MATCHED_ONLY` as soon as tests share a mock server and run in parallel. This also applies to two test runs that use one server.

`MATCHED_ONLY` leaves the webhooks that no test waited for, so reset a long-lived server from time to time.

A failed cleanup is logged as a warning, and the test keeps its result.

## Templates

A webhook must pass every matcher of the template. The matchers run in the order you add them, and the first one that fails ends the check.

```java
WebhookTemplate<OrderEvent> largeOrder =
    WebhookTemplate.builder("large order", OrderEvent.class)
        .matchField("event", "order.completed")
        .matchField("data.items.0.sku", "WIDGET-A")
        .matchPartial(Map.of("data", Map.of("status", "CONFIRMED", "currency", "EUR")))
        .matchPredicate("amount above 1000", order -> order.data().amount() > 1000)
        .timeout(Duration.ofSeconds(60))
        .interval(Duration.ofSeconds(2))
        .build();
```

| Method | Passes when |
| --- | --- |
| `matchField(path, value)` | The value at the path is equal. Dots separate field names and array indexes. A missing field never matches |
| `matchPartial(expected)` | The body contains everything in `expected`. Extra fields are ignored at every level |
| `matchPredicate(description, condition)` | The condition returns true for the typed body. The description appears in the timeout error |

- Values are compared as JSON, so `7`, `7L` and `7.0` are equal, and `7` and `"7"` differ.
- Arrays in a partial match need the same length: `[1, 2]` does not match `[1, 2, 3]`. Use a predicate for part of an array.
- `matchPartial` takes a map or any object Jackson can write. A null field in it must be null in the body, so a map is the better choice for a few fields.
- A predicate skips webhooks without a body and bodies that do not fit the type. An `AssertionError` counts as no match. Any other exception ends the wait, so put a `matchField` first when other kinds of webhooks reach the same server.

Match on an id that belongs to the test. Otherwise a parallel test's webhook can match too.

The body type is a class, a `TypeReference` for generic types, or nothing. `WebhookTemplate.builder("name")` gives the body as Jackson's `JsonNode`.

`copy()` on the builder gives independent variants of one base:

```java
WebhookTemplate.Builder<OrderEvent> order =
    WebhookTemplate.builder("order", OrderEvent.class).matchField("event", "order.completed");

WebhookTemplate<OrderEvent> orderA = order.copy().matchField("data.orderId", "A").build();
WebhookTemplate<OrderEvent> orderB = order.copy().matchField("data.orderId", "B").build();
```

## Waiting and reading

```java
ReceivedWebhook<MovieEvent> first = registry.waitFor(movieCreated);
List<ReceivedWebhook<MovieEvent>> two = registry.waitForCount(movieCreated, 2);

List<ReceivedWebhook<JsonNode>> all = registry.received();
List<ReceivedWebhook<JsonNode>> posts =
    registry.received(WebhookFilter.builder().method("POST").urlPattern("/webhooks").build());
```

`waitFor` returns the earliest match. `waitForCount` returns the earliest matches, oldest first, and exactly as many as you ask for. `received` returns at once.

A `WebhookFilter` selects by `since` (this time or later, by the mock server's clock), `method` and `urlPattern` (a regular expression that may match any part of the URL).

`ReceivedWebhook` has `id()`, `url()`, `method()`, `headers()`, `body()`, `rawBody()`, `json()` and `receivedAt()`. Header lookups ignore case. A body that is not JSON is a string node, and `json()` is false.

### Only webhooks of this test

When you create a registry, it reads the journal once and remembers the ids it finds. It ignores those webhooks from then on. The clocks of the test and the mock server are never compared, so these cases work:

- The mock server's clock is ahead or behind.
- The expected webhook arrives in the same millisecond as an older one.

This also means that creating a registry fails when the mock server is down.

## Errors

All exceptions are unchecked.

| Exception | Thrown when |
| --- | --- |
| `WebhookTimeoutException` | Too few matching webhooks arrived in time |
| `WebhookPayloadException` | A webhook passed every matcher, and its body does not fit the type |
| `WebhookProviderException` | The mock server's answer is an error or is not in the expected format |
| `ApiNetworkException` | The mock server did not answer when the registry was created |
| `RecurseCommandException` | Reading the journal failed during a wait. The cause is one of the two exceptions above |
| `RecursePredicateException` | A predicate threw something other than an `AssertionError` |

The timeout message lists the matchers and the last ten webhooks:

```text
Webhook "movie.deleted" not received within 10000 ms. Expected 1, matched 0 of 2 received.
Matchers: field(event="movie.deleted"), field(data.id=7)
Received:
  2026-01-01T10:00:00.120Z POST http://localhost:8080/webhooks {"event":"movie.created","data":{"id":7}}
  2026-01-01T10:00:00.450Z POST http://localhost:8080/webhooks (not JSON) "plain text"
```

The exception also has `templateName()`, `timeout()`, `totalReceived()`, `receivedWebhooks()` and `matcherDetails()`. The message shows bodies, cut after 1000 characters, and leaves out headers. Keep secrets out of webhook bodies in test environments, or out of the logs that print this message.

## WireMock provider

| Method | WireMock endpoint |
| --- | --- |
| `list(filter)` | `GET /__admin/requests` |
| `delete(id)` | `DELETE /__admin/requests/{id}` |
| `reset()` | `DELETE /__admin/requests`, which keeps the stubs |
| `count(filter)` | Counts the result of `list` |
| `countByCriteria(criteria)` | `POST /__admin/requests/count` |
| `removeByCriteria(criteria)` | `POST /__admin/requests/remove` |

The criteria are a WireMock request pattern, such as `Map.of("method", "POST", "urlPath", "/webhooks")`.

## Other mock servers

Implement `WebhookProvider` with the server's own API:

```java
class CustomWebhookProvider implements WebhookProvider {

  record Entry(
      String id, String url, String method, Map<String, String> headers, String body, Instant at) {}

  private final ApiRequest apiRequest;

  CustomWebhookProvider(ApiRequest apiRequest) {
    this.apiRequest = apiRequest;
  }

  @Override
  public List<ReceivedWebhook<JsonNode>> list(WebhookFilter filter) {
    return apiRequest
        .get("/received")
        .logStep(false)
        .send(new TypeReference<List<Entry>>() {})
        .body()
        .stream()
        .map(
            entry ->
                ReceivedWebhook.parse(
                    entry.id(),
                    entry.url(),
                    entry.method(),
                    entry.headers(),
                    entry.body(),
                    entry.at()))
        .filter(filter::matches)
        .toList();
  }

  @Override
  public void delete(String id) {
    apiRequest.delete("/received/" + id).logStep(false).send();
  }

  @Override
  public void reset() {
    apiRequest.delete("/received").logStep(false).send();
  }
}
```

- `ReceivedWebhook.parse` reads the body as JSON and keeps other text as it is.
- `filter.matches` applies the time, method and URL conditions.
- A webhook must keep the same id every time it is listed. If the server has no ids, derive one from the recorded data. A counter that starts again or grows with each call breaks the registry.
- `delete` does nothing when the server cannot delete a single webhook.
- Override `setUp` and `tearDown` for work before and after each test. The JUnit extension calls them.

## Differences from TypeScript

| TypeScript | Java |
| --- | --- |
| `webhookTemplate<T>(name)` | `WebhookTemplate.builder(name, T.class)` |
| `withTimeout(ms)`, `withInterval(ms)` | `timeout(Duration)`, `interval(Duration)` |
| `clone()` | `copy()` |
| The `webhookProvider` and `webhookConfig` fixtures | `@WebhookTest` with a factory class |
| `getReceivedWebhooks`, `deleteById`, `resetJournal`, `getCount` | `list`, `delete`, `reset`, `count` |
| `getReceived()` returns the whole journal | `received()` returns what arrived since the registry was created |
| Older webhooks are excluded by comparing the test's clock with the server's | They are excluded by id |
| WireMock's `since` leaves out webhooks of that same millisecond | They are included |
| Matches come in the order of the journal | The earliest match comes first |
| The body type is not checked at run time | Jackson converts the body, and a mismatch is an error |
| A field matcher compares objects by identity, so they never match | Objects and arrays match when their content is equal |
| The timeout message has counts and matchers | It also lists the webhooks |
| A webhook that is not JSON logs a warning at every check | It appears in the timeout message |
| An answer with an error status from the mock server goes unnoticed or fails later | `WebhookProviderException` |
| `toJSON()` on the timeout error | Left out. Use the accessors |

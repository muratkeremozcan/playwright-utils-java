package io.github.muratkeremozcan.playwrightutils.webhook;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Sends webhooks to a mock server, as the application under test would. */
final class MockServerWebhooks {

  private static final HttpClient CLIENT = HttpClient.newHttpClient();

  private MockServerWebhooks() {}

  static void send(String baseUrl, String body) {
    var request =
        HttpRequest.newBuilder(URI.create(baseUrl + "/webhooks"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
    try {
      CLIENT.send(request, HttpResponse.BodyHandlers.discarding());
    } catch (IOException failure) {
      throw new IllegalStateException(failure);
    } catch (InterruptedException interruption) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interruption);
    }
  }

  static CompletableFuture<Void> sendLater(String baseUrl, String body, Duration delay) {
    return CompletableFuture.runAsync(
        () -> send(baseUrl, body),
        CompletableFuture.delayedExecutor(delay.toMillis(), TimeUnit.MILLISECONDS));
  }
}

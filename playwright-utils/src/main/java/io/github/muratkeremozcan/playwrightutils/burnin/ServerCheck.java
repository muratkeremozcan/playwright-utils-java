package io.github.muratkeremozcan.playwrightutils.burnin;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;

/** Tells whether the server that some tests call is up. */
final class ServerCheck {

  private static final Duration TIMEOUT = Duration.ofSeconds(5);

  private ServerCheck() {}

  /** Returns true for any HTTP answer, because no route is known to exist. */
  static boolean answers(String url) {
    try (var client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build()) {
      // The time limit covers the headers only, and a GET could then wait for an endless body.
      var request = HttpRequest.newBuilder(URI.create(url)).HEAD().timeout(TIMEOUT).build();
      client.send(request, BodyHandlers.discarding());
      return true;
    } catch (IOException e) {
      return false;
    } catch (IllegalArgumentException e) {
      throw new BurnInException("Invalid BASE_URL '%s'".formatted(url), e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new BurnInException("Interrupted while calling %s".formatted(url), e);
    }
  }
}

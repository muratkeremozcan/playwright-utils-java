package io.github.muratkeremozcan.playwrightutils.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import io.github.muratkeremozcan.playwrightutils.recurse.RecursePredicateException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class WebhookRegistryTest {

  private static final Instant TIME = Instant.parse("2020-01-01T10:00:00.123Z");
  private static final WebhookRegistryOptions FAST =
      WebhookRegistryOptions.builder()
          .timeout(Duration.ofMillis(30))
          .interval(Duration.ofMillis(5))
          .build();
  private static final WebhookRegistryOptions FAST_MATCHED_ONLY =
      WebhookRegistryOptions.builder()
          .timeout(Duration.ofMillis(30))
          .interval(Duration.ofMillis(5))
          .cleanup(CleanupStrategy.MATCHED_ONLY)
          .build();

  private final InMemoryProvider provider = new InMemoryProvider();

  record Movie(int id) {}

  @Test
  void returnsNewWebhookThatSharesItsMillisecondWithAnOlderOne() {
    provider.receive("older", "{\"id\": 1}", TIME);
    var registry = new WebhookRegistry(provider, FAST);
    provider.receive("new", "{\"id\": 1}", TIME);

    assertThat(registry.waitFor(movie(1)).id()).isEqualTo("new");
    assertThat(registry.received()).extracting(ReceivedWebhook::id).containsExactly("new");
  }

  @Test
  void neverReturnsAnOlderWebhookOfTheSameMillisecond() {
    provider.receive("older", "{\"id\": 1}", TIME);
    var registry = new WebhookRegistry(provider, FAST);

    assertThatThrownBy(() -> registry.waitFor(movie(1)))
        .isInstanceOf(WebhookTimeoutException.class)
        .hasMessageContaining("matched 0 of 0 received");
  }

  @Test
  void worksWhenTheJournalClockIsYearsBehindOrAhead() {
    for (var clock : List.of(TIME, Instant.parse("2100-01-01T00:00:00Z"))) {
      provider.reset();
      provider.receive("older", "{\"id\": 1}", clock);
      var registry = new WebhookRegistry(provider, FAST);
      provider.receive("new", "{\"id\": 1}", clock.plusMillis(1));

      assertThat(registry.waitFor(movie(1)).id()).isEqualTo("new");
    }
  }

  @Test
  void asksOnlyForWebhooksFromTheNewestOlderOneOn() {
    provider.receive("newest", "{}", TIME);
    provider.receive("oldest", "{}", TIME.minusSeconds(9));
    var registry = new WebhookRegistry(provider, FAST);

    registry.received(WebhookFilter.builder().method("POST").build());

    assertThat(provider.filters.getLast().since()).contains(TIME);
    assertThat(provider.filters.getLast().method()).contains("POST");
  }

  @Test
  void returnsTheEarliestMatchesWhateverTheOrderOfTheJournal() {
    final var registry = new WebhookRegistry(provider, FAST);
    provider.receive("third", "{\"id\": 1}", TIME.plusSeconds(3));
    provider.receive("second", "{\"id\": 1}", TIME.plusSeconds(2));
    provider.receive("first", "{\"id\": 1}", TIME.plusSeconds(1));

    assertThat(registry.waitFor(movie(1)).id()).isEqualTo("first");
    assertThat(registry.waitForCount(movie(1), 2))
        .extracting(ReceivedWebhook::id)
        .containsExactly("first", "second");
  }

  @Test
  void reportsHowManyMatchedWhenTooFewArrive() {
    var registry = new WebhookRegistry(provider, FAST);
    provider.receive("1", "{\"id\": 1}", TIME);

    assertThatThrownBy(() -> registry.waitForCount(movie(1), 3))
        .isInstanceOf(WebhookTimeoutException.class)
        .hasMessageContaining("Expected 3, matched 1 of 1 received.");
  }

  @Test
  void rejectsCountBelowOne() {
    var registry = new WebhookRegistry(provider, FAST);

    assertThatThrownBy(() -> registry.waitForCount(movie(1), 0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void prefersTheTimeoutOfTheTemplate() {
    var registry = new WebhookRegistry(provider);
    var template =
        WebhookTemplate.builder("quick")
            .timeout(Duration.ofMillis(20))
            .interval(Duration.ofMillis(5))
            .build();

    var failure =
        catchThrowableOfType(WebhookTimeoutException.class, () -> registry.waitFor(template));

    assertThat(failure.timeout()).isEqualTo(Duration.ofMillis(20));
    assertThat(failure.templateName()).isEqualTo("quick");
    assertThat(failure).hasMessageContaining("Matchers: none");
  }

  @Test
  void showsRawTextOfBodiesThatAreNotJson() {
    var registry = new WebhookRegistry(provider, FAST);
    provider.receive("text", "oops: \"broken\"\n{", TIME);
    provider.receive("empty", "", TIME);

    var failure =
        catchThrowableOfType(WebhookTimeoutException.class, () -> registry.waitFor(movie(1)));

    assertThat(failure)
        .hasMessageContaining("(not JSON) \"oops: \\\"broken\\\"\\n{\"")
        .hasMessageContaining("(no body)");
    assertThat(failure.receivedWebhooks().getFirst().rawBody()).isEqualTo("oops: \"broken\"\n{");
    assertThat(failure.receivedWebhooks().getFirst().json()).isFalse();
  }

  @Test
  void cutsLongBodiesInTheMessageOnly() {
    var registry = new WebhookRegistry(provider, FAST);
    var body = "\"" + "x".repeat(5_000) + "\"";
    provider.receive("long", body, TIME);

    var failure =
        catchThrowableOfType(WebhookTimeoutException.class, () -> registry.waitFor(movie(1)));

    assertThat(failure.getMessage()).hasSizeLessThan(3_000).contains("cut, see");
    assertThat(failure.receivedWebhooks().getFirst().rawBody()).isEqualTo(body);
  }

  @Test
  void saysWhenBodyDoesNotFitTheTypeOfPredicate() {
    var registry = new WebhookRegistry(provider, FAST);
    provider.receive("1", "{\"id\": \"abc\"}", TIME);
    var template =
        WebhookTemplate.builder("movie", Movie.class)
            .matchPredicate("id is positive", movie -> movie.id() > 0)
            .build();

    assertThatThrownBy(() -> registry.waitFor(template))
        .isInstanceOf(WebhookTimeoutException.class)
        .hasMessageContaining("A body does not fit " + Movie.class.getName());
  }

  @Test
  void failsAtOnceWhenTheMatchDoesNotFitTheType() {
    var registry = new WebhookRegistry(provider, FAST);
    provider.receive("1", "{\"id\": \"abc\"}", TIME);
    var template = WebhookTemplate.builder("movie", Movie.class).matchField("id", "abc").build();

    assertThatThrownBy(() -> registry.waitFor(template))
        .isInstanceOf(WebhookPayloadException.class)
        .hasMessageContaining("Webhook \"movie\" matched")
        .hasMessageContaining("{\"id\": \"abc\"}");
  }

  @Test
  void stopsWhenThePredicateThrows() {
    var registry = new WebhookRegistry(provider, FAST);
    provider.receive("1", "{}", TIME);
    var template =
        WebhookTemplate.builder("broken")
            .matchPredicate("reads a missing field", body -> body.get("a").isNull())
            .build();

    assertThatThrownBy(() -> registry.waitFor(template))
        .isInstanceOf(RecursePredicateException.class)
        .hasCauseInstanceOf(NullPointerException.class);
  }

  @Test
  void resetsTheJournalByDefault() {
    var registry = new WebhookRegistry(provider);
    provider.receive("1", "{}", TIME);

    registry.cleanup();

    assertThat(provider.journal).isEmpty();
    assertThat(provider.deleted).isEmpty();
  }

  @Test
  void deletesOnlyWhatItReturned() {
    var registry = new WebhookRegistry(provider, FAST_MATCHED_ONLY);
    List.of("1", "2", "3").forEach(id -> provider.receive(id, "{\"id\": 1}", TIME));
    provider.receive("4", "{\"id\": 4}", TIME);
    registry.waitForCount(movie(1), 2);
    registry.waitFor(movie(1));

    registry.cleanup();
    registry.cleanup();

    assertThat(provider.deleted).containsExactly("1", "2");
    assertThat(provider.journal).extracting(ReceivedWebhook::id).containsExactly("3", "4");
  }

  @Test
  void triesEveryDeletionWhenOneFails() {
    var failing =
        new InMemoryProvider() {
          @Override
          public void delete(String id) {
            super.delete(id);
            throw new WebhookProviderException("cannot delete " + id);
          }
        };
    var registry = new WebhookRegistry(failing, FAST_MATCHED_ONLY);
    failing.receive("1", "{\"id\": 1}", TIME);
    failing.receive("2", "{\"id\": 1}", TIME);
    registry.waitForCount(movie(1), 2);

    assertThatThrownBy(registry::cleanup)
        .hasMessage("cannot delete 1")
        .satisfies(failure -> assertThat(failure.getSuppressed()).hasSize(1));
    assertThat(failing.journal).isEmpty();
  }

  private static WebhookTemplate<Movie> movie(int id) {
    return WebhookTemplate.builder("movie " + id, Movie.class).matchField("id", id).build();
  }
}

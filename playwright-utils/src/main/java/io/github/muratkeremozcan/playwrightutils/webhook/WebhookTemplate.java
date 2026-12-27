package io.github.muratkeremozcan.playwrightutils.webhook;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.JsonNode;

/**
 * Describes the webhook a test waits for. Immutable, so tests can share an instance.
 *
 * <pre>{@code
 * var movieCreated =
 *     WebhookTemplate.builder("movie.created", MovieEvent.class)
 *         .matchField("event", "movie.created")
 *         .matchField("data.id", movieId)
 *         .build();
 * }</pre>
 *
 * @param <T> the type of the body
 */
public final class WebhookTemplate<T> {

  private final String name;
  private final JavaType type;
  private final List<PayloadMatcher> matchers;
  private final Duration timeout;
  private final Duration interval;

  private WebhookTemplate(Builder<T> builder) {
    name = builder.name;
    type = builder.type;
    matchers = List.copyOf(builder.matchers);
    timeout = builder.timeout;
    interval = builder.interval;
  }

  /**
   * Starts a template whose body is a JSON tree.
   *
   * @param name names the webhook in logs and errors
   */
  public static Builder<JsonNode> builder(String name) {
    return builder(name, JsonNode.class);
  }

  /**
   * Starts a template with a typed body.
   *
   * @param name names the webhook in logs and errors
   * @param type what Jackson converts the body to; fields that the type lacks are ignored
   */
  public static <T> Builder<T> builder(String name, Class<T> type) {
    return new Builder<>(name, Payloads.typeOf(type));
  }

  /**
   * Starts a template with a generic body type, such as {@code new TypeReference<Event<Movie>>()
   * {}}.
   *
   * @param name names the webhook in logs and errors
   * @param type what Jackson converts the body to; fields that the type lacks are ignored
   */
  public static <T> Builder<T> builder(String name, TypeReference<T> type) {
    return new Builder<>(name, Payloads.typeOf(type));
  }

  /** Returns the name used in logs and errors. */
  public String name() {
    return name;
  }

  Optional<Duration> timeout() {
    return Optional.ofNullable(timeout);
  }

  Optional<Duration> interval() {
    return Optional.ofNullable(interval);
  }

  List<String> matcherDetails() {
    return matchers.stream().map(PayloadMatcher::description).toList();
  }

  boolean matches(ReceivedWebhook<JsonNode> webhook) {
    return matchers.stream().allMatch(matcher -> matcher.test().test(webhook.body()));
  }

  ReceivedWebhook<T> typed(ReceivedWebhook<JsonNode> webhook) {
    try {
      return webhook.withBody(Payloads.convert(webhook.body(), type));
    } catch (JacksonException failure) {
      throw new WebhookPayloadException(
          "Webhook \"%s\" matched, but its body does not fit %s: %s. Body: %s"
              .formatted(name, type.toCanonical(), failure.getOriginalMessage(), webhook.rawBody()),
          failure);
    }
  }

  /** Explains why the body does not fit the type, or returns empty when it does. */
  Optional<String> misfit(ReceivedWebhook<JsonNode> webhook) {
    try {
      Payloads.convert(webhook.body(), type);
      return Optional.empty();
    } catch (JacksonException failure) {
      return Optional.of(type.toCanonical() + ": " + failure.getOriginalMessage());
    }
  }

  /**
   * Collects the matchers of a template. A webhook must pass all of them. They run in the order
   * they were added, and the first one that fails ends the check.
   *
   * @param <T> the type of the body
   */
  public static final class Builder<T> {

    private final String name;
    private final JavaType type;
    private final List<PayloadMatcher> matchers = new ArrayList<>();
    private Duration timeout;
    private Duration interval;

    private Builder(String name, JavaType type) {
      this.name = Objects.requireNonNull(name, "name");
      this.type = type;
    }

    /**
     * Requires an exact value at a path.
     *
     * @param path field names and array indexes separated by dots, such as {@code
     *     data.items.0.sku}; a missing part means no match
     * @param value compared as JSON, so numbers are equal whatever their Java type
     */
    public Builder<T> matchField(String path, Object value) {
      matchers.add(PayloadMatcher.field(path, value));
      return this;
    }

    /**
     * Requires the body to contain everything in the expected value. Extra fields in the body are
     * ignored at every level. Arrays must have the same length, and their elements are compared in
     * order.
     *
     * @param expected a map or any object Jackson can write; a null field must be null in the body
     */
    public Builder<T> matchPartial(Object expected) {
      matchers.add(PayloadMatcher.partial(expected));
      return this;
    }

    /**
     * Requires a condition on the typed body. A webhook without a body, or with one that does not
     * fit the type, is no match. The same goes for an {@link AssertionError} from the condition.
     * Anything else it throws ends the wait.
     *
     * @param description explains the condition in a timeout report
     * @param condition tests the body
     */
    public Builder<T> matchPredicate(String description, Predicate<? super T> condition) {
      Objects.requireNonNull(condition, "condition");
      matchers.add(
          new PayloadMatcher(
              "predicate(%s)".formatted(description), body -> passes(body, condition)));
      return this;
    }

    private boolean passes(JsonNode body, Predicate<? super T> condition) {
      T payload;
      try {
        payload = Payloads.convert(body, type);
      } catch (JacksonException failure) {
        return false;
      }
      try {
        return payload != null && condition.test(payload);
      } catch (AssertionError failure) {
        return false;
      }
    }

    /** Sets how long to wait for this webhook. Without it the registry's timeout applies. */
    public Builder<T> timeout(Duration value) {
      timeout = WebhookRegistryOptions.requirePositive("timeout", value);
      return this;
    }

    /** Sets the pause between checks. Without it the registry's interval applies. */
    public Builder<T> interval(Duration value) {
      interval = WebhookRegistryOptions.requirePositive("interval", value);
      return this;
    }

    /** Returns a copy. Changes to the copy leave this builder as it is. */
    public Builder<T> copy() {
      var copy = new Builder<T>(name, type);
      copy.matchers.addAll(matchers);
      copy.timeout = timeout;
      copy.interval = interval;
      return copy;
    }

    /** Returns the template. */
    public WebhookTemplate<T> build() {
      return new WebhookTemplate<>(this);
    }
  }
}

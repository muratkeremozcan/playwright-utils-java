package io.github.muratkeremozcan.playwrightutils.webhook;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/** Selects received webhooks by time, method and URL. Immutable. */
public final class WebhookFilter {

  private static final WebhookFilter ALL = builder().build();

  private final Instant since;
  private final String method;
  private final Pattern urlPattern;

  private WebhookFilter(Builder builder) {
    since = builder.since;
    method = builder.method;
    urlPattern = builder.urlPattern;
  }

  /** Returns a filter that every webhook passes. */
  public static WebhookFilter all() {
    return ALL;
  }

  /** Returns a builder that starts without conditions. */
  public static Builder builder() {
    return new Builder();
  }

  /** Returns the earliest time to include, or empty when time does not matter. */
  public Optional<Instant> since() {
    return Optional.ofNullable(since);
  }

  /** Returns the method in upper case, or empty when it does not matter. */
  public Optional<String> method() {
    return Optional.ofNullable(method);
  }

  /** Returns the URL pattern, or empty when the URL does not matter. */
  public Optional<Pattern> urlPattern() {
    return Optional.ofNullable(urlPattern);
  }

  /** Returns whether the webhook meets every condition. */
  public boolean matches(ReceivedWebhook<?> webhook) {
    // Journals record milliseconds. Finer digits in `since` would exclude its own millisecond.
    return (since == null || webhook.receivedAt().toEpochMilli() >= since.toEpochMilli())
        && (method == null || method.equalsIgnoreCase(webhook.method()))
        && (urlPattern == null || urlPattern.matcher(webhook.url()).find());
  }

  /** Returns this filter with the later one of both times. */
  WebhookFilter notBefore(Instant time) {
    if (time == null || since != null && since.isAfter(time)) {
      return this;
    }
    var builder = builder().since(time);
    builder.method = method;
    builder.urlPattern = urlPattern;
    return builder.build();
  }

  /** Builds a filter. */
  public static final class Builder {

    private Instant since;
    private String method;
    private Pattern urlPattern;

    private Builder() {}

    /**
     * Includes webhooks received at this time or later, by the mock server's clock. The comparison
     * uses whole milliseconds.
     */
    public Builder since(Instant time) {
      since = Objects.requireNonNull(time, "time");
      return this;
    }

    /** Includes webhooks sent with this HTTP method, in any case. */
    public Builder method(String name) {
      method = name.toUpperCase(Locale.ROOT);
      return this;
    }

    /**
     * Includes webhooks whose URL contains a match of this regular expression.
     *
     * @throws java.util.regex.PatternSyntaxException if the expression is invalid
     */
    public Builder urlPattern(String regex) {
      urlPattern = Pattern.compile(regex);
      return this;
    }

    /** Returns the filter. */
    public WebhookFilter build() {
      return new WebhookFilter(this);
    }
  }
}

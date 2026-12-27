package io.github.muratkeremozcan.playwrightutils.internal;

import com.microsoft.playwright.APIRequest;
import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.Playwright;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;

/**
 * Gives each thread of a JUnit run its own Playwright objects, because Playwright Java objects are
 * not thread-safe. JUnit closes the runtime, and everything it created, when the run ends.
 */
public final class PlaywrightRuntime implements AutoCloseable {

  /** The JUnit configuration parameter that sets the base URL. */
  public static final String BASE_URL_PARAMETER = "playwright-utils.base-url";

  /** The environment variable that sets the base URL when the parameter is absent. */
  public static final String BASE_URL_VARIABLE = "BASE_URL";

  private static final Namespace NAMESPACE = Namespace.create(PlaywrightRuntime.class);
  private static final Map<String, String> NO_BROWSERS =
      Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1");

  private final Optional<String> baseUrl;
  private final Queue<Playwright> created = new ConcurrentLinkedQueue<>();
  private final ThreadLocal<Playwright> playwright = ThreadLocal.withInitial(this::create);
  private final ThreadLocal<APIRequestContext> requestContext =
      ThreadLocal.withInitial(this::newRequestContext);

  PlaywrightRuntime(Optional<String> baseUrl) {
    this.baseUrl = baseUrl;
  }

  /** Returns the runtime of the JUnit run that the context belongs to. */
  public static PlaywrightRuntime forRun(ExtensionContext context) {
    return context
        .getRoot()
        .getStore(NAMESPACE)
        .getOrComputeIfAbsent(
            PlaywrightRuntime.class,
            key ->
                new PlaywrightRuntime(
                    resolveBaseUrl(context::getConfigurationParameter, System::getenv)),
            PlaywrightRuntime.class);
  }

  static Optional<String> resolveBaseUrl(
      Function<String, Optional<String>> parameters, UnaryOperator<String> environment) {
    return parameters
        .apply(BASE_URL_PARAMETER)
        .filter(url -> !url.isBlank())
        .or(() ->
            Optional.ofNullable(environment.apply(BASE_URL_VARIABLE))
                .filter(url -> !url.isBlank()));
  }

  /** Returns the configured base URL, or empty when none is set. */
  public Optional<String> baseUrl() {
    return baseUrl;
  }

  /** Returns the current thread's Playwright instance. */
  public Playwright playwright() {
    return playwright.get();
  }

  /**
   * Returns the current thread's request context. Every test on the thread shares it, cookies
   * included.
   */
  public APIRequestContext requestContext() {
    return requestContext.get();
  }

  /**
   * Creates a request context without cookies on the current thread's Playwright instance. The
   * caller disposes it on the same thread.
   */
  public APIRequestContext newRequestContext() {
    var options = new APIRequest.NewContextOptions();
    baseUrl.ifPresent(options::setBaseURL);
    return playwright().request().newContext(options);
  }

  @Override
  public void close() {
    for (var next = created.poll(); next != null; next = created.poll()) {
      next.close();
    }
  }

  private Playwright create() {
    var instance = Playwright.create(new Playwright.CreateOptions().setEnv(NO_BROWSERS));
    created.add(instance);
    return instance;
  }
}

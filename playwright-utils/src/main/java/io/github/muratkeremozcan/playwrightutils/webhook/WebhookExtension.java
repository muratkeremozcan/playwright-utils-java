package io.github.muratkeremozcan.playwrightutils.webhook;

import com.microsoft.playwright.APIRequestContext;
import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import io.github.muratkeremozcan.playwrightutils.internal.PlaywrightRuntime;
import java.time.Duration;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;
import org.junit.jupiter.api.extension.ExtensionContext.Store;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolutionException;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.platform.commons.support.AnnotationSupport;
import org.junit.platform.commons.support.ReflectionSupport;

/**
 * Injects a {@link WebhookRegistry} into tests and cleans up after each one. Register it with
 * {@link WebhookTest}, which also names the provider.
 *
 * <p>Each test gets its own registry, provider and request context. A failure during cleanup is
 * logged as a warning and leaves the test result as it is.
 */
public final class WebhookExtension implements ParameterResolver {

  private static final Namespace NAMESPACE = Namespace.create(WebhookExtension.class);

  /** Creates the extension. JUnit calls this. */
  public WebhookExtension() {
    // Everything is created when a test asks for a registry.
  }

  /** Makes a constructor parameter belong to one test, as a method parameter does. */
  @Override
  public ExtensionContextScope getTestInstantiationExtensionContextScope(ExtensionContext root) {
    return ExtensionContextScope.TEST_METHOD;
  }

  @Override
  public boolean supportsParameter(ParameterContext parameter, ExtensionContext context) {
    return parameter.getParameter().getType() == WebhookRegistry.class;
  }

  @Override
  public Object resolveParameter(ParameterContext parameter, ExtensionContext context) {
    if (context.getTestMethod().isEmpty()) {
      throw new ParameterResolutionException(
          "A WebhookRegistry belongs to one test. Take it in a test method, @BeforeEach or"
              + " @AfterEach");
    }
    var store = context.getStore(NAMESPACE);
    var existing = store.get(RegistryResource.class, RegistryResource.class);
    return existing == null ? open(context, store) : existing.registry();
  }

  // The store closes its values in reverse order, also when a later step here fails.
  private static WebhookRegistry open(ExtensionContext context, Store store) {
    var settings = settings(context);
    var runtime = PlaywrightRuntime.forRun(context);

    var requestContext = runtime.newRequestContext();
    store.put(RequestResource.class, new RequestResource(requestContext));

    var apiRequest = new ApiRequest(requestContext, runtime.baseUrl().orElse(null));
    var provider = ReflectionSupport.newInstance(settings.provider()).create(apiRequest);
    provider.setUp();
    store.put(ProviderResource.class, new ProviderResource(provider));

    var registry =
        new WebhookRegistry(
            provider,
            WebhookRegistryOptions.builder()
                .timeout(Duration.ofMillis(settings.timeoutMillis()))
                .interval(Duration.ofMillis(settings.intervalMillis()))
                .cleanup(settings.cleanup())
                .build());
    store.put(RegistryResource.class, new RegistryResource(registry));
    return registry;
  }

  private static WebhookTest settings(ExtensionContext context) {
    var testClass = context.getRequiredTestClass();
    return AnnotationSupport.findAnnotation(
            testClass, WebhookTest.class, context.getEnclosingTestClasses())
        .orElseThrow(() ->
            new ParameterResolutionException(
                ("%s names no webhook provider. Annotate it with @WebhookTest(provider ="
                        + " YourFactory.class), where YourFactory implements"
                        + " WebhookProviderFactory")
                    .formatted(testClass.getName())));
  }

  // Providers are user code and may check their server with an assertion library.
  private static void warnOnFailure(String action, Runnable step) {
    try {
      step.run();
    } catch (RuntimeException | AssertionError failure) {
      Loggers.get().warning("Webhook %s failed: %s".formatted(action, failure.getMessage()));
    }
  }

  private record RequestResource(APIRequestContext requestContext) implements AutoCloseable {

    @Override
    public void close() {
      requestContext.dispose();
    }
  }

  private record ProviderResource(WebhookProvider provider) implements AutoCloseable {

    @Override
    public void close() {
      warnOnFailure("provider teardown", provider::tearDown);
    }
  }

  private record RegistryResource(WebhookRegistry registry) implements AutoCloseable {

    @Override
    public void close() {
      warnOnFailure("cleanup", registry::cleanup);
    }
  }
}

package io.github.muratkeremozcan.playwrightutils.api;

import com.microsoft.playwright.APIRequestContext;
import io.github.muratkeremozcan.playwrightutils.internal.PlaywrightRuntime;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;

/**
 * Injects an {@link ApiRequest} into tests, lifecycle methods and constructors.
 *
 * <p>Each test gets its own request context, so cookies never reach another test. A
 * {@code @BeforeAll} method gets a separate one that lives as long as its class. The base URL comes
 * from the JUnit configuration parameter {@code playwright-utils.base-url}, then from the
 * environment variable {@code BASE_URL}.
 */
public final class ApiRequestExtension implements ParameterResolver {

  private static final Namespace NAMESPACE = Namespace.create(ApiRequestExtension.class);

  /** Creates the extension. JUnit calls this. */
  public ApiRequestExtension() {
    // Nothing to set up: request contexts are created on demand.
  }

  /** Makes a constructor parameter belong to one test, as a method parameter does. */
  @Override
  public ExtensionContextScope getTestInstantiationExtensionContextScope(ExtensionContext root) {
    return ExtensionContextScope.TEST_METHOD;
  }

  @Override
  public boolean supportsParameter(ParameterContext parameter, ExtensionContext context) {
    return parameter.getParameter().getType() == ApiRequest.class;
  }

  @Override
  public Object resolveParameter(ParameterContext parameter, ExtensionContext context) {
    // A store also finds values of its parents. The id keeps a test from receiving the instance,
    // and the cookies, of its class.
    return context
        .getStore(NAMESPACE)
        .computeIfAbsent(context.getUniqueId(), id -> Session.open(context), Session.class)
        .apiRequest();
  }

  /** The store closes it when the test or class ends. */
  private record Session(APIRequestContext requestContext, ApiRequest apiRequest)
      implements AutoCloseable {

    static Session open(ExtensionContext context) {
      var runtime = PlaywrightRuntime.forRun(context);
      var requestContext = runtime.newRequestContext();
      return new Session(
          requestContext, new ApiRequest(requestContext, runtime.baseUrl().orElse(null)));
    }

    @Override
    public void close() {
      requestContext.dispose();
    }
  }
}

package io.github.muratkeremozcan.playwrightutils.auth;

import com.microsoft.playwright.APIRequestContext;
import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import io.github.muratkeremozcan.playwrightutils.internal.PlaywrightRuntime;
import java.lang.annotation.Annotation;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolutionException;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.platform.commons.support.AnnotationSupport;

/**
 * Injects a token from {@link AuthSession#configured()} into each {@link AuthToken} parameter of
 * tests, lifecycle methods and constructors.
 *
 * <p>The user comes from the parameter, then from {@link AuthUser} on the method, the class and its
 * enclosing classes, then from the provider. {@link AuthSessionEnabled} turns auth off. A login
 * gets a request context of its own, with the base URL from the JUnit configuration parameter
 * {@code playwright-utils.base-url} or the environment variable {@code BASE_URL}.
 */
public final class AuthSessionExtension implements ParameterResolver {

  /** Creates the extension. JUnit calls this. */
  public AuthSessionExtension() {
    // Nothing to set up: the session is read when a test asks for a token.
  }

  /** Lets a constructor parameter follow the annotations of the test method. */
  @Override
  public ExtensionContextScope getTestInstantiationExtensionContextScope(ExtensionContext root) {
    return ExtensionContextScope.TEST_METHOD;
  }

  @Override
  public boolean supportsParameter(ParameterContext parameter, ExtensionContext context) {
    return parameter.isAnnotated(AuthToken.class);
  }

  @Override
  public Object resolveParameter(ParameterContext parameter, ExtensionContext context) {
    if (parameter.getParameter().getType() != String.class) {
      throw new ParameterResolutionException("@AuthToken needs a String parameter");
    }
    var enabled =
        nearest(AuthSessionEnabled.class, parameter, context)
            .map(AuthSessionEnabled::value)
            .orElse(true);
    if (!enabled) {
      Loggers.get().debug("Auth is disabled, so the token is empty");
      return "";
    }
    var options = new AuthOptions(Optional.empty(), user(parameter, context));
    try (var request = new LoginRequest(PlaywrightRuntime.forRun(context))) {
      return AuthSession.configured().token(request::open, options);
    }
  }

  private static Optional<String> user(ParameterContext parameter, ExtensionContext context) {
    return parameter
        .findAnnotation(AuthToken.class)
        .map(AuthToken::value)
        .filter(Predicate.not(String::isEmpty))
        .or(() -> nearest(AuthUser.class, parameter, context).map(AuthUser::value));
  }

  /**
   * Finds an annotation on the method that declares the parameter, then on the test method, then on
   * the class and outward. The first two differ for a {@code @BeforeEach} method.
   */
  private static <A extends Annotation> Optional<A> nearest(
      Class<A> type, ParameterContext parameter, ExtensionContext context) {
    return Stream.concat(
            Stream.of(parameter.getDeclaringExecutable()), context.getTestMethod().stream())
        .flatMap(method -> AnnotationSupport.findAnnotation(method, type).stream())
        .findFirst()
        .or(() ->
            context
                .getTestClass()
                .flatMap(testClass ->
                    AnnotationSupport.findAnnotation(
                        testClass, type, context.getEnclosingTestClasses())));
  }

  /** Opens a request context only when a login needs one, because that starts Playwright. */
  private static final class LoginRequest implements AutoCloseable {

    private final PlaywrightRuntime runtime;
    private Optional<APIRequestContext> opened = Optional.empty();

    LoginRequest(PlaywrightRuntime runtime) {
      this.runtime = runtime;
    }

    APIRequestContext open() {
      var requestContext = runtime.newRequestContext();
      opened = Optional.of(requestContext);
      return requestContext;
    }

    @Override
    public void close() {
      opened.ifPresent(APIRequestContext::dispose);
    }
  }
}

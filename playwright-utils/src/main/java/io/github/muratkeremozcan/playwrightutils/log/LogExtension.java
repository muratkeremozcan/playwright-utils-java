package io.github.muratkeremozcan.playwrightutils.log;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.function.Function;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.DynamicTestInvocationContext;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;
import org.junit.jupiter.api.extension.InvocationInterceptor;
import org.junit.jupiter.api.extension.ReflectiveInvocationContext;

/**
 * Tells {@link Log#log} which test is running, so each test gets its own log file. Also makes the
 * other utilities log through it.
 */
public final class LogExtension
    implements BeforeAllCallback,
        BeforeEachCallback,
        AfterEachCallback,
        AfterAllCallback,
        InvocationInterceptor {

  private static final Namespace NAMESPACE = Namespace.create(LogExtension.class);

  /** Creates the extension. JUnit calls this. */
  public LogExtension() {
    Log.connectFeatures();
  }

  @Override
  public void beforeAll(ExtensionContext context) {
    ThreadIdentity.enter(Optional.empty());
  }

  @Override
  public void beforeEach(ExtensionContext context) {
    ThreadIdentity.enter(testOf(context));
  }

  @Override
  public void afterEach(ExtensionContext context) {
    ThreadIdentity.leave(testOf(context));
  }

  @Override
  public void afterAll(ExtensionContext context) {
    ThreadIdentity.leave(Optional.empty());
  }

  // JUnit can run these methods on another thread than the callbacks, as with
  // @Timeout(threadMode = SEPARATE_THREAD), so each of them enters the test again.

  @Override
  public void interceptBeforeEachMethod(
      Invocation<Void> invocation,
      ReflectiveInvocationContext<Method> method,
      ExtensionContext context)
      throws Throwable {
    runWithin(invocation, context);
  }

  @Override
  public void interceptTestMethod(
      Invocation<Void> invocation,
      ReflectiveInvocationContext<Method> method,
      ExtensionContext context)
      throws Throwable {
    runWithin(invocation, context);
  }

  @Override
  public void interceptTestTemplateMethod(
      Invocation<Void> invocation,
      ReflectiveInvocationContext<Method> method,
      ExtensionContext context)
      throws Throwable {
    runWithin(invocation, context);
  }

  @Override
  public <T> T interceptTestFactoryMethod(
      Invocation<T> invocation,
      ReflectiveInvocationContext<Method> method,
      ExtensionContext context)
      throws Throwable {
    return runWithin(invocation, context);
  }

  @Override
  public void interceptDynamicTest(
      Invocation<Void> invocation, DynamicTestInvocationContext test, ExtensionContext context)
      throws Throwable {
    runWithin(invocation, context);
  }

  @Override
  public void interceptAfterEachMethod(
      Invocation<Void> invocation,
      ReflectiveInvocationContext<Method> method,
      ExtensionContext context)
      throws Throwable {
    runWithin(invocation, context);
  }

  private static <T> T runWithin(Invocation<T> invocation, ExtensionContext context)
      throws Throwable {
    var test = testOf(context);
    ThreadIdentity.enter(test);
    try {
      return invocation.proceed();
    } finally {
      ThreadIdentity.leave(test);
    }
  }

  /** Describes the test once, so every thread that runs a part of it sees the same worker. */
  private static Optional<LoggedTest> testOf(ExtensionContext context) {
    return Optional.of(
        context
            .getStore(NAMESPACE)
            .computeIfAbsent(context.getUniqueId(), id -> describe(context), LoggedTest.class));
  }

  private static LoggedTest describe(ExtensionContext context) {
    var className = nearest(context, ExtensionContext::getTestClass).map(Class::getName);
    var method = nearest(context, ExtensionContext::getTestMethod).map(Method::getName);
    // Repeated, parameterized and dynamic tests sit below the context of their method.
    var isInvocation = context.getParent().flatMap(ExtensionContext::getTestMethod).isPresent();
    var name = method.orElse("");
    return new LoggedTest(
        context.getUniqueId(),
        className.orElse(""),
        isInvocation ? name + " " + context.getDisplayName() : name,
        ThreadIdentity.threadWorker());
  }

  private static <T> Optional<T> nearest(
      ExtensionContext context, Function<ExtensionContext, Optional<T>> property) {
    return property
        .apply(context)
        .or(() -> context.getParent().flatMap(parent -> nearest(parent, property)));
  }
}

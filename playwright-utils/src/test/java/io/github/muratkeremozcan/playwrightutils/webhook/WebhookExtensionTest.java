package io.github.muratkeremozcan.playwrightutils.webhook;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.fail;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;
import static org.junit.platform.testkit.engine.EventConditions.finishedWithFailure;
import static org.junit.platform.testkit.engine.TestExecutionResultConditions.instanceOf;
import static org.junit.platform.testkit.engine.TestExecutionResultConditions.message;

import com.github.tomakehurst.wiremock.WireMockServer;
import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import io.github.muratkeremozcan.playwrightutils.internal.Logger;
import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ParameterResolutionException;
import org.junit.platform.testkit.engine.EngineExecutionResults;
import org.junit.platform.testkit.engine.EngineTestKit;
import org.junit.platform.testkit.engine.Events;
import tools.jackson.databind.JsonNode;

class WebhookExtensionTest {

  private static final List<String> WARNINGS = new CopyOnWriteArrayList<>();
  private static final List<String> CALLS = new CopyOnWriteArrayList<>();
  private static final List<Thread> THREADS = new CopyOnWriteArrayList<>();
  private static final CyclicBarrier BOTH_SENT = new CyclicBarrier(2);

  private static final WireMockServer SERVER = new WireMockServer(options().dynamicPort());

  @BeforeEach
  void prepare() {
    WARNINGS.clear();
    CALLS.clear();
    THREADS.clear();
    SERVER.start();
    SERVER.resetAll();
    Loggers.register(new WarningLogger());
  }

  @AfterEach
  void restore() {
    Loggers.reset();
    SERVER.stop();
  }

  @Test
  void injectsRegistryBackedByTheNamedProviderAndEmptiesTheJournal() {
    MockServerWebhooks.send(SERVER.baseUrl(), "{\"id\": 9}");

    assertPassed(run(false, InjectionCase.class), 1);

    assertThat(SERVER.getAllServeEvents()).isEmpty();
    assertThat(WARNINGS).isEmpty();
  }

  @Test
  void explainsMissingProvider() {
    assertFailed(
        run(false, NoProviderCase.class).testEvents(),
        "NoProviderCase names no webhook provider. Annotate it with @WebhookTest(provider =");
  }

  @Test
  void refusesRegistryForWholeClass() {
    assertFailed(
        run(false, WholeClassCase.class).containerEvents(),
        "A WebhookRegistry belongs to one test");
  }

  @Test
  void keepsTheResultWhenTheJournalIsOfflineAtCleanup() {
    assertPassed(run(false, OfflineCase.class), 1);

    assertThat(WARNINGS).singleElement().asString().startsWith("Webhook cleanup failed: ");
  }

  @Test
  void runsTheProviderLifecycleInOrderAndSurvivesItsFailures() {
    assertPassed(run(false, LifecycleCase.class), 1);

    assertThat(CALLS).containsExactly("setUp", "list", "test", "reset", "tearDown");
    assertThat(WARNINGS)
        .containsExactly(
            "Webhook cleanup failed: reset failed",
            "Webhook provider teardown failed: tearDown failed");
  }

  @Test
  void findsTheProviderOnComposedAnnotationAndOuterClass() {
    assertPassed(run(false, ComposedCase.class), 2);
  }

  @Test
  void keepsParallelTestsApartWithMatchedOnlyCleanup() {
    assertPassed(run(true, FirstParallelCase.class, SecondParallelCase.class), 2);

    assertThat(THREADS).hasSize(2).doesNotHaveDuplicates();
    assertThat(SERVER.getAllServeEvents())
        .extracting(event -> event.getRequest().getBodyAsString())
        .containsExactlyInAnyOrder("{\"id\": 101}", "{\"id\": 102}");
  }

  private static EngineExecutionResults run(boolean parallel, Class<?>... cases) {
    return EngineTestKit.engine("junit-jupiter")
        .selectors(List.of(cases).stream().map(type -> selectClass(type)).toList())
        .configurationParameter("playwright-utils.base-url", SERVER.baseUrl())
        .configurationParameter(
            "junit.jupiter.execution.parallel.enabled", String.valueOf(parallel))
        .configurationParameter(
            "junit.jupiter.execution.parallel.mode.classes.default", "concurrent")
        .configurationParameter("junit.jupiter.execution.parallel.config.strategy", "fixed")
        .configurationParameter("junit.jupiter.execution.parallel.config.fixed.parallelism", "2")
        .execute();
  }

  private static void assertPassed(EngineExecutionResults results, int tests) {
    results.testEvents().assertStatistics(stats -> stats.started(tests).succeeded(tests));
  }

  private static void assertFailed(Events events, String expected) {
    events
        .assertThatEvents()
        .haveExactly(
            1,
            finishedWithFailure(
                instanceOf(ParameterResolutionException.class),
                message(text -> text.contains(expected))));
  }

  private static WebhookTemplate<Movie> movie(int id) {
    return WebhookTemplate.builder("movie " + id, Movie.class).matchField("id", id).build();
  }

  record Movie(int id) {}

  static class WireMockFactory implements WebhookProviderFactory {

    @Override
    public WebhookProvider create(ApiRequest apiRequest) {
      return new WireMockWebhookProvider(apiRequest);
    }
  }

  static class FailingFactory implements WebhookProviderFactory {

    @Override
    public WebhookProvider create(ApiRequest apiRequest) {
      return new InMemoryProvider() {

        @Override
        public void setUp() {
          CALLS.add("setUp");
        }

        @Override
        public List<ReceivedWebhook<JsonNode>> list(WebhookFilter filter) {
          CALLS.add("list");
          return super.list(filter);
        }

        @Override
        public void reset() {
          CALLS.add("reset");
          throw new AssertionError("reset failed");
        }

        @Override
        public void tearDown() {
          CALLS.add("tearDown");
          throw new IllegalStateException("tearDown failed");
        }
      };
    }
  }

  @Tag("fixture")
  @WebhookTest(provider = WireMockFactory.class, timeoutMillis = 150, intervalMillis = 20)
  static class InjectionCase {

    private final WebhookRegistry ofConstructor;
    private WebhookRegistry ofSetUp;

    InjectionCase(WebhookRegistry registry) {
      ofConstructor = registry;
    }

    @BeforeEach
    void setUp(WebhookRegistry registry) {
      ofSetUp = registry;
    }

    @Test
    void receivesWebhook(WebhookRegistry registry) {
      assertThat(registry).isSameAs(ofSetUp).isSameAs(ofConstructor);
      MockServerWebhooks.send(SERVER.baseUrl(), "{\"id\": 1}");

      assertThat(registry.waitFor(movie(1)).body()).isEqualTo(new Movie(1));

      var failure =
          catchThrowableOfType(WebhookTimeoutException.class, () -> registry.waitFor(movie(9)));
      assertThat(failure.timeout()).isEqualTo(Duration.ofMillis(150));
    }
  }

  @Tag("fixture")
  @ExtendWith(WebhookExtension.class)
  static class NoProviderCase {

    @Test
    void neverRuns(WebhookRegistry registry) {
      fail("ran with " + registry);
    }
  }

  @Tag("fixture")
  @WebhookTest(provider = WireMockFactory.class)
  static class WholeClassCase {

    @BeforeAll
    static void setUp(WebhookRegistry registry) {
      fail("ran with " + registry);
    }

    @Test
    void neverRuns() {
      fail("ran");
    }
  }

  @Tag("fixture")
  @WebhookTest(provider = WireMockFactory.class)
  static class OfflineCase {

    @Test
    void stopsTheServer(WebhookRegistry registry) {
      assertThat(registry.received()).isEmpty();
      SERVER.stop();
    }
  }

  @Tag("fixture")
  @WebhookTest(provider = FailingFactory.class)
  static class LifecycleCase {

    @Test
    void runs(WebhookRegistry registry) {
      assertThat(registry).isNotNull();
      CALLS.add("test");
    }
  }

  @WebhookTest(provider = WireMockFactory.class)
  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.TYPE)
  @interface MovieWebhookTest {}

  @Tag("fixture")
  @MovieWebhookTest
  static class ComposedCase {

    @Test
    void outer(WebhookRegistry registry) {
      assertThat(registry.received()).isEmpty();
    }

    @Nested
    class Inner {

      @Test
      void inner(WebhookRegistry registry) {
        assertThat(registry.received()).isEmpty();
      }
    }
  }

  private static final class ParallelSteps {

    private ParallelSteps() {}

    /** Sends one webhook to wait for and one that nobody matches. */
    static void sendAndWait(WebhookRegistry registry, int id) throws Exception {
      THREADS.add(Thread.currentThread());
      MockServerWebhooks.send(SERVER.baseUrl(), "{\"id\": %d}".formatted(id));
      MockServerWebhooks.send(SERVER.baseUrl(), "{\"id\": %d}".formatted(id + 100));
      BOTH_SENT.await(30, TimeUnit.SECONDS);
      assertThat(registry.waitFor(movie(id)).body().id()).isEqualTo(id);
    }
  }

  @Tag("fixture")
  @WebhookTest(provider = WireMockFactory.class, cleanup = CleanupStrategy.MATCHED_ONLY)
  static class FirstParallelCase {

    @Test
    void runs(WebhookRegistry registry) throws Exception {
      ParallelSteps.sendAndWait(registry, 1);
    }
  }

  @Tag("fixture")
  @WebhookTest(provider = WireMockFactory.class, cleanup = CleanupStrategy.MATCHED_ONLY)
  static class SecondParallelCase {

    @Test
    void runs(WebhookRegistry registry) throws Exception {
      ParallelSteps.sendAndWait(registry, 2);
    }
  }

  private static final class WarningLogger implements Logger {

    @Override
    public void info(String message) {
      // Only warnings matter here.
    }

    @Override
    public void step(String message) {
      // Only warnings matter here.
    }

    @Override
    public void success(String message) {
      // Only warnings matter here.
    }

    @Override
    public void warning(String message) {
      WARNINGS.add(message);
    }

    @Override
    public void error(String message) {
      // Only warnings matter here.
    }

    @Override
    public void debug(String message) {
      // Only warnings matter here.
    }
  }
}

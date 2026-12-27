package io.github.muratkeremozcan.playwrightutils.internal;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.platform.testkit.engine.EngineTestKit;

@WireMockTest
class PlaywrightRuntimeTest {

  private static final Map<Class<?>, Playwright> SEEN = new ConcurrentHashMap<>();
  private static final Map<Class<?>, String> BASE_URLS = new ConcurrentHashMap<>();
  private static final CyclicBarrier BOTH_RUNNING = new CyclicBarrier(2);

  @Test
  void givesParallelTestClassesTheirOwnInstanceAndClosesBoth(WireMockRuntimeInfo server) {
    EngineTestKit.engine("junit-jupiter")
        .selectors(selectClass(FirstCase.class), selectClass(SecondCase.class))
        .configurationParameter("junit.jupiter.execution.parallel.enabled", "true")
        .configurationParameter(
            "junit.jupiter.execution.parallel.mode.classes.default", "concurrent")
        .configurationParameter("junit.jupiter.execution.parallel.config.strategy", "fixed")
        .configurationParameter("junit.jupiter.execution.parallel.config.fixed.parallelism", "2")
        .configurationParameter(PlaywrightRuntime.BASE_URL_PARAMETER, server.getHttpBaseUrl())
        .execute()
        .testEvents()
        .assertStatistics(stats -> stats.started(2).succeeded(2));

    assertThat(SEEN).containsOnlyKeys(FirstCase.class, SecondCase.class);
    assertThat(SEEN.get(FirstCase.class)).isNotSameAs(SEEN.get(SecondCase.class));
    assertThat(SEEN.values())
        .allSatisfy(instance ->
            assertThatThrownBy(() -> instance.request().newContext())
                .isInstanceOf(PlaywrightException.class));
    assertThat(BASE_URLS.values()).containsOnly(server.getHttpBaseUrl());
  }

  @Test
  void reusesTheInstanceAndRequestContextWithinOneThread() {
    try (var runtime = new PlaywrightRuntime(Optional.empty())) {
      assertThat(runtime.playwright()).isSameAs(runtime.playwright());
      assertThat(runtime.requestContext()).isSameAs(runtime.requestContext());
    }
  }

  @Test
  void resolvesRelativePathsAndKeepsCookiesOutOfNewContexts(WireMockRuntimeInfo server) {
    server
        .getWireMock()
        .register(get("/login").willReturn(ok().withHeader("Set-Cookie", "app-jwt=secret")));
    server.getWireMock().register(get("/movies").willReturn(ok()));

    try (var runtime = new PlaywrightRuntime(Optional.of(server.getHttpBaseUrl()))) {
      runtime.requestContext().get("/login");

      assertThat(runtime.newRequestContext().get("/movies").status()).isEqualTo(200);
    }

    server
        .getWireMock()
        .verifyThat(getRequestedFor(urlEqualTo("/movies")).withHeader("Cookie", absent()));
  }

  @Test
  void prefersTheJunitParameterOverTheVariable() {
    assertThat(resolve(Optional.of("http://parameter"), "http://variable"))
        .contains("http://parameter");
  }

  @Test
  void fallsBackToTheVariable() {
    assertThat(resolve(Optional.empty(), "http://variable")).contains("http://variable");
    assertThat(resolve(Optional.of(" "), "http://variable")).contains("http://variable");
  }

  @Test
  void isEmptyWhenNeitherIsSet() {
    assertThat(resolve(Optional.empty(), null)).isEmpty();
    assertThat(resolve(Optional.empty(), "")).isEmpty();
  }

  private static Optional<String> resolve(Optional<String> parameter, String variable) {
    return PlaywrightRuntime.resolveBaseUrl(
        name -> "playwright-utils.base-url".equals(name) ? parameter : Optional.empty(),
        name -> "BASE_URL".equals(name) ? variable : null);
  }

  static class RecordInstance implements BeforeEachCallback {

    @Override
    public void beforeEach(ExtensionContext context) throws Exception {
      // Both classes wait here, so neither can finish before the other has started.
      BOTH_RUNNING.await(30, TimeUnit.SECONDS);
      var runtime = PlaywrightRuntime.forRun(context);
      assertThat(runtime.requestContext()).isNotNull();
      SEEN.put(context.getRequiredTestClass(), runtime.playwright());
      BASE_URLS.put(context.getRequiredTestClass(), runtime.baseUrl().orElseThrow());
    }
  }

  @Tag("fixture")
  @ExtendWith(RecordInstance.class)
  static class FirstCase {

    @Test
    void runs() {
      assertThat(SEEN).containsKey(FirstCase.class);
    }
  }

  @Tag("fixture")
  @ExtendWith(RecordInstance.class)
  static class SecondCase {

    @Test
    void runs() {
      assertThat(SEEN).containsKey(SecondCase.class);
    }
  }
}

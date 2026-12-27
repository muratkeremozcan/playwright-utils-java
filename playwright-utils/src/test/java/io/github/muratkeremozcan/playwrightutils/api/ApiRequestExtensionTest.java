package io.github.muratkeremozcan.playwrightutils.api;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.platform.testkit.engine.EngineTestKit;

@WireMockTest
class ApiRequestExtensionTest {

  private static final List<ApiRequest> INJECTED = new CopyOnWriteArrayList<>();
  private static final List<Thread> THREADS = new CopyOnWriteArrayList<>();
  private static final CyclicBarrier BOTH_LOGGED_IN = new CyclicBarrier(2);

  @BeforeEach
  void stubServer(WireMockRuntimeInfo server) {
    INJECTED.clear();
    THREADS.clear();
    for (var user : List.of("first", "second", "class")) {
      server
          .getWireMock()
          .register(
              get("/login/" + user)
                  .willReturn(ok().withHeader("Set-Cookie", "app-jwt=" + user + "; Path=/")));
    }
    server.getWireMock().register(get(urlMatching("/movies.*")).willReturn(ok()));
  }

  @Test
  void injectsWorkingUtility(WireMockRuntimeInfo server) {
    run(server, 1, false, InjectionCase.class);

    server.getWireMock().verifyThat(1, getRequestedFor(urlEqualTo("/movies")));
  }

  @Test
  void keepsTheLoginCookieInsideItsTest(WireMockRuntimeInfo server) {
    run(server, 2, false, CookieCase.class);

    assertThat(THREADS).hasSize(2);
    assertThat(THREADS.get(0)).isSameAs(THREADS.get(1));
    server
        .getWireMock()
        .verifyThat(
            1,
            getRequestedFor(urlEqualTo("/movies/first"))
                .withHeader("Cookie", equalTo("app-jwt=first")));
    server
        .getWireMock()
        .verifyThat(
            1, getRequestedFor(urlEqualTo("/movies/second")).withHeader("Cookie", absent()));
  }

  @Test
  void disposesTheRequestContextAfterEachTest(WireMockRuntimeInfo server) {
    run(server, 2, false, DisposalCase.class);

    assertThat(INJECTED).hasSize(2).doesNotHaveDuplicates();
  }

  @Test
  void sharesOneInstanceWithinTestAndSeparatesTheClass(WireMockRuntimeInfo server) {
    run(server, 1, false, LifecycleCase.class);

    server
        .getWireMock()
        .verifyThat(1, getRequestedFor(urlEqualTo("/movies")).withHeader("Cookie", absent()));
  }

  @Test
  void keepsParallelTestsApart(WireMockRuntimeInfo server) {
    run(server, 2, true, FirstParallelCase.class, SecondParallelCase.class);

    assertThat(THREADS).hasSize(2).doesNotHaveDuplicates();
    for (var user : List.of("first", "second")) {
      server
          .getWireMock()
          .verifyThat(
              1,
              getRequestedFor(urlEqualTo("/movies/" + user))
                  .withHeader("Cookie", equalTo("app-jwt=" + user)));
    }
  }

  private static void run(
      WireMockRuntimeInfo server, int tests, boolean parallel, Class<?>... cases) {
    EngineTestKit.engine("junit-jupiter")
        .selectors(List.of(cases).stream().map(type -> selectClass(type)).toList())
        .configurationParameter("playwright-utils.base-url", server.getHttpBaseUrl())
        .configurationParameter(
            "junit.jupiter.execution.parallel.enabled", String.valueOf(parallel))
        .configurationParameter(
            "junit.jupiter.execution.parallel.mode.classes.default", "concurrent")
        .configurationParameter("junit.jupiter.execution.parallel.config.strategy", "fixed")
        .configurationParameter("junit.jupiter.execution.parallel.config.fixed.parallelism", "2")
        .execute()
        .testEvents()
        .assertStatistics(stats -> stats.started(tests).succeeded(tests));
  }

  @Tag("fixture")
  @ExtendWith(ApiRequestExtension.class)
  static class InjectionCase {

    @Test
    void sendsRequest(ApiRequest apiRequest) {
      assertThat(apiRequest.get("/movies").send().status()).isEqualTo(200);
    }
  }

  @Tag("fixture")
  @ExtendWith(ApiRequestExtension.class)
  @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
  static class CookieCase {

    @Test
    @Order(1)
    void logsIn(ApiRequest apiRequest) {
      THREADS.add(Thread.currentThread());
      apiRequest.get("/login/first").send();
      assertThat(apiRequest.get("/movies/first").send().status()).isEqualTo(200);
    }

    @Test
    @Order(2)
    void startsLoggedOut(ApiRequest apiRequest) {
      THREADS.add(Thread.currentThread());
      assertThat(apiRequest.get("/movies/second").send().status()).isEqualTo(200);
    }
  }

  @Tag("fixture")
  @ExtendWith(ApiRequestExtension.class)
  static class DisposalCase {

    @Test
    void one(ApiRequest apiRequest) {
      checkEarlierInstances(apiRequest);
    }

    @Test
    void two(ApiRequest apiRequest) {
      checkEarlierInstances(apiRequest);
    }

    private static void checkEarlierInstances(ApiRequest apiRequest) {
      for (var earlier : INJECTED) {
        assertThatThrownBy(() -> earlier.get("/movies").retry(ApiRetryConfig.none()).send())
            .isInstanceOf(ApiNetworkException.class)
            .hasMessageContaining("closed");
      }
      INJECTED.add(apiRequest);
    }
  }

  @Tag("fixture")
  @ExtendWith(ApiRequestExtension.class)
  static class LifecycleCase {

    private static ApiRequest ofClass;
    private final ApiRequest ofConstructor;
    private ApiRequest ofSetUp;

    LifecycleCase(ApiRequest apiRequest) {
      ofConstructor = apiRequest;
    }

    @BeforeAll
    static void logIn(ApiRequest apiRequest) {
      ofClass = apiRequest;
      apiRequest.get("/login/class").send();
    }

    @BeforeEach
    void setUp(ApiRequest apiRequest) {
      ofSetUp = apiRequest;
    }

    @Test
    void receivesTheInstanceOfTheTest(ApiRequest apiRequest) {
      assertThat(apiRequest).isSameAs(ofSetUp).isSameAs(ofConstructor).isNotSameAs(ofClass);
      apiRequest.get("/movies").send();
    }
  }

  private static final class ParallelSteps {

    private ParallelSteps() {}

    static void logInAndRead(ApiRequest apiRequest, String user) throws Exception {
      THREADS.add(Thread.currentThread());
      apiRequest.get("/login/" + user).send();
      BOTH_LOGGED_IN.await(30, TimeUnit.SECONDS);
      assertThat(apiRequest.get("/movies/" + user).send().status()).isEqualTo(200);
    }
  }

  @Tag("fixture")
  @ExtendWith(ApiRequestExtension.class)
  static class FirstParallelCase {

    @Test
    void runs(ApiRequest apiRequest) throws Exception {
      ParallelSteps.logInAndRead(apiRequest, "first");
    }
  }

  @Tag("fixture")
  @ExtendWith(ApiRequestExtension.class)
  static class SecondParallelCase {

    @Test
    void runs(ApiRequest apiRequest) throws Exception {
      ParallelSteps.logInAndRead(apiRequest, "second");
    }
  }
}

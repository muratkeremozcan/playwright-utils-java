package io.github.muratkeremozcan.playwrightutils.auth;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;
import static org.junit.platform.testkit.engine.EventConditions.finishedWithFailure;
import static org.junit.platform.testkit.engine.TestExecutionResultConditions.message;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.RequestOptions;
import java.io.IOException;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.platform.testkit.engine.EngineExecutionResults;
import org.junit.platform.testkit.engine.EngineTestKit;
import org.junit.platform.testkit.engine.Events;

@WireMockTest
@Timeout(60)
class AuthSessionExtensionTest {

  /** What each place in a fixture received. */
  private static final Map<String, String> RECEIVED = new ConcurrentHashMap<>();

  private static final List<APIRequestContext> LOGIN_CONTEXTS = new CopyOnWriteArrayList<>();

  @TempDir private Path root;

  private final Map<String, String> variables = new HashMap<>();
  private final UserTokens provider = new UserTokens();

  @BeforeEach
  void configureSession() {
    RECEIVED.clear();
    LOGIN_CONTEXTS.clear();
    configure(provider);
  }

  @Test
  void injectsTheDefaultUserThenTheNamedUserThenNobody() {
    runSuccessfully(3, ThreeTestsCase.class);

    assertThat(RECEIVED)
        .containsOnly(
            entry("default", "token-default"), entry("admin", "token-admin"), entry("off", ""));
    assertThat(users()).containsExactlyInAnyOrder("default", "admin");
  }

  @Test
  void prefersTheParameterThenTheMethodThenTheClass() {
    runSuccessfully(3, PrecedenceCase.class);

    assertThat(RECEIVED)
        .containsOnly(
            entry("class", "token-reader"),
            entry("method", "token-admin"),
            entry("first", "token-owner"),
            entry("second", "token-editor"),
            entry("third", "token-admin"));
  }

  @Test
  void logsInOncePerUserAcrossTestsAndRuns() {
    runSuccessfully(3, PrecedenceCase.class);
    runSuccessfully(3, PrecedenceCase.class);

    assertThat(users()).containsExactlyInAnyOrder("reader", "admin", "owner", "editor");
  }

  @Test
  void letsNestedAndDerivedClassesInheritAnnotations() {
    runSuccessfully(4, OuterCase.class);
    runSuccessfully(1, DerivedCase.class);

    assertThat(RECEIVED)
        .containsOnly(
            entry("inherited", "token-reader"),
            entry("overridden", "token-admin"),
            entry("nearest", "token-admin"),
            entry("nested off", ""),
            entry("derived", "token-reader"));
  }

  @Test
  void turnsAuthOffForClassAndBackOnForMethod() {
    runSuccessfully(4, DisabledCase.class);

    assertThat(RECEIVED)
        .containsOnly(
            entry("off", ""),
            entry("named", ""),
            entry("nested", ""),
            entry("on", "token-default"));
    assertThat(users()).containsExactly("default");
  }

  @Test
  void findsAnnotationsInsideComposedOnes() {
    runSuccessfully(4, ComposedCase.class);

    assertThat(RECEIVED)
        .containsOnly(
            entry("class", "token-reader"),
            entry("method", "token-admin"),
            entry("parameter", "token-admin"),
            entry("off", ""));
  }

  @Test
  void givesConstructorAndSetUpTheUserOfTheTest() {
    runSuccessfully(1, LifecycleCase.class);
    runSuccessfully(1, SharedInstanceCase.class);

    assertThat(RECEIVED)
        .containsOnly(
            entry("before all", "token-reader"),
            entry("constructor", "token-admin"),
            entry("before each", "token-admin"),
            entry("before each with own user", "token-owner"),
            entry("test", "token-admin"),
            entry("shared constructor", "token-reader"));
  }

  @Test
  void worksNextToParameterizedArguments() {
    runSuccessfully(2, ParameterizedCase.class);

    assertThat(RECEIVED).containsOnly(entry("one", "token-admin"), entry("two", "token-admin"));
  }

  @Test
  void readsTheEnvironmentFromTheVariable() {
    runSuccessfully(3, ThreeTestsCase.class);
    variables.put("TEST_ENV", "staging");
    runSuccessfully(3, ThreeTestsCase.class);
    // A plain call in the same run must find the token that the extension stored.
    AuthSession.configured().token(AuthOptions.forUser("admin"));

    assertThat(provider.logins.stream().map(login -> login.environment() + "/" + login.user()))
        .containsExactlyInAnyOrder(
            "local/default", "local/admin", "staging/default", "staging/admin");
  }

  @Test
  void failsTheTestWithUserAndEnvironmentWhenTheLoginFails() {
    variables.put("TEST_ENV", "staging");
    configure(
        new UserTokens() {
          @Override
          public StorageState login(LoginContext context) throws IOException {
            throw new IOException("connection refused");
          }
        });

    assertFailure(NamedCase.class, "Login failed as user 'admin' in environment 'staging'");
    assertThat(RECEIVED).isEmpty();
  }

  @Test
  void namesTheSetupCallWhenNoProviderIsConfigured() throws Exception {
    // The configuration is global and has no reset, so an untouched copy comes from a new loader.
    try (var loader = new IsolatedLoader()) {
      assertFailure(loader.loadClass(NamedCase.class.getName()), "AuthSession.configure(provider)");
      runSuccessfully(1, loader.loadClass(OnlyDisabledCase.class.getName()));
    }
  }

  @Test
  void explainsParameterOfAnotherType() {
    assertFailure(WrongTypeCase.class, "@AuthToken needs a String parameter");
    assertThat(users()).isEmpty();
  }

  @Test
  void givesEachLoginItsOwnRequestContext(WireMockRuntimeInfo server) {
    var http = new HttpLogin(1);
    configure(http);
    stubLogins(server);

    run(false, server.getHttpBaseUrl(), PrecedenceCase.class)
        .testEvents()
        .assertStatistics(stats -> stats.succeeded(3));

    assertThat(RECEIVED)
        .containsEntry("first", "token-owner")
        .containsEntry("class", "token-reader");
    server.getWireMock().verifyThat(4, postRequestedFor(urlEqualTo("/login")));
    // A cookie here would mean that a login saw the session of an earlier one.
    server
        .getWireMock()
        .verifyThat(4, postRequestedFor(urlEqualTo("/login")).withHeader("Cookie", absent()));
  }

  @Test
  void disposesTheRequestContextAfterTheLogin(WireMockRuntimeInfo server) {
    stubLogins(server);

    runDisposalCase(server).assertStatistics(stats -> stats.succeeded(1));

    assertThat(LOGIN_CONTEXTS).hasSize(1);
    assertThat(RECEIVED).containsKey("disposed");
  }

  @Test
  void disposesTheRequestContextOfFailedLogin(WireMockRuntimeInfo server) {
    // Without a stub, the server answers 404 and the login fails.
    runDisposalCase(server).assertStatistics(stats -> stats.failed(1));

    assertThat(LOGIN_CONTEXTS).hasSize(1);
    assertThat(RECEIVED).containsKey("disposed");
  }

  private Events runDisposalCase(WireMockRuntimeInfo server) {
    configure(new HttpLogin(1));
    return run(false, server.getHttpBaseUrl(), DisposalCase.class).testEvents();
  }

  @Test
  void keepsParallelTestsApartAndSharesOneLogin(WireMockRuntimeInfo server) {
    var http = new HttpLogin(2);
    configure(http);
    stubLogins(server);

    run(true, server.getHttpBaseUrl(), FirstParallelCase.class, SecondParallelCase.class)
        .testEvents()
        .assertStatistics(stats -> stats.succeeded(2));

    assertThat(RECEIVED)
        .containsOnly(
            entry("first", "token-admin"),
            entry("first shared", "token-default"),
            entry("second", "token-reader"),
            entry("second shared", "token-default"));
    server
        .getWireMock()
        .verifyThat(
            1, postRequestedFor(urlEqualTo("/login")).withHeader("X-User", equalTo("default")));
    server.getWireMock().verifyThat(3, postRequestedFor(urlEqualTo("/login")));
  }

  private static void stubLogins(WireMockRuntimeInfo server) {
    for (var user : List.of("default", "reader", "admin", "owner", "editor")) {
      server
          .getWireMock()
          .register(
              post("/login")
                  .withHeader("X-User", equalTo(user))
                  .willReturn(ok().withHeader("Set-Cookie", "app-jwt=token-" + user + "; Path=/")));
    }
  }

  private void configure(AuthProvider anyProvider) {
    AuthSession.configure(
        AuthSession.builder(anyProvider)
            .storageDir(root)
            .environmentVariables(variables::get)
            .build());
  }

  private List<String> users() {
    return provider.logins.stream().map(LoginContext::user).toList();
  }

  private static void assertFailure(Class<?> fixture, String text) {
    run(false, "http://localhost", fixture)
        .testEvents()
        .assertStatistics(stats -> stats.started(1).failed(1))
        .failed()
        .assertThatEvents()
        .haveExactly(1, finishedWithFailure(message(actual -> actual.contains(text))));
  }

  private static void runSuccessfully(int tests, Class<?> fixture) {
    run(false, "http://localhost", fixture)
        .testEvents()
        .assertStatistics(stats -> stats.started(tests).succeeded(tests));
  }

  private static EngineExecutionResults run(
      boolean parallel, String baseUrl, Class<?>... fixtures) {
    return EngineTestKit.engine("junit-jupiter")
        .selectors(List.of(fixtures).stream().map(type -> selectClass(type)).toList())
        .configurationParameter("playwright-utils.base-url", baseUrl)
        .configurationParameter(
            "junit.jupiter.execution.parallel.enabled", String.valueOf(parallel))
        .configurationParameter(
            "junit.jupiter.execution.parallel.mode.classes.default", "concurrent")
        .configurationParameter("junit.jupiter.execution.parallel.config.strategy", "fixed")
        .configurationParameter("junit.jupiter.execution.parallel.config.fixed.parallelism", "2")
        .execute();
  }

  /** Issues a token that names its user. */
  private static class UserTokens extends StubProvider {

    @Override
    public StorageState login(LoginContext context) throws Exception {
      logins.add(context);
      return StorageState.ofCookie(COOKIE, "token-" + context.user(), "localhost");
    }
  }

  /** Logs in over HTTP. Named users wait until the given number of them is logging in. */
  private static final class HttpLogin extends StubProvider {

    private final CyclicBarrier together;

    HttpLogin(int together) {
      this.together = new CyclicBarrier(together);
    }

    @Override
    public StorageState login(LoginContext context) throws Exception {
      logins.add(context);
      if (!"default".equals(context.user())) {
        together.await(30, TimeUnit.SECONDS);
      }
      var request = context.apiRequest().orElseThrow();
      LOGIN_CONTEXTS.add(request);
      var options = RequestOptions.create().setHeader("X-User", context.user());
      assertThat(request.post("/login", options).status()).isEqualTo(200);
      return StorageState.parse(request.storageState());
    }
  }

  @Tag("fixture")
  @ExtendWith(AuthSessionExtension.class)
  static class ThreeTestsCase {

    @Test
    void asDefault(@AuthToken String token) {
      RECEIVED.put("default", token);
    }

    @Test
    @AuthUser("admin")
    void asAdmin(@AuthToken String token) {
      RECEIVED.put("admin", token);
    }

    @Test
    @AuthSessionEnabled(false)
    void withoutAuth(@AuthToken String token) {
      RECEIVED.put("off", token);
    }
  }

  @Tag("fixture")
  @ExtendWith(AuthSessionExtension.class)
  @AuthUser("reader")
  static class PrecedenceCase {

    @Test
    void ofClass(@AuthToken String token) {
      RECEIVED.put("class", token);
    }

    @Test
    @AuthUser("admin")
    void ofMethod(@AuthToken String token) {
      RECEIVED.put("method", token);
    }

    @Test
    @AuthUser("admin")
    void ofParameters(
        @AuthToken("owner") String first,
        @AuthToken("editor") String second,
        @AuthToken String third) {
      RECEIVED.putAll(Map.of("first", first, "second", second, "third", third));
    }
  }

  @Tag("fixture")
  @ExtendWith(AuthSessionExtension.class)
  @AuthUser("reader")
  static class OuterCase {

    @Nested
    class Inheriting {

      @Test
      void inherits(@AuthToken String token) {
        RECEIVED.put("inherited", token);
      }
    }

    @Nested
    @AuthUser("admin")
    class Overriding {

      @Test
      void overrides(@AuthToken String token) {
        RECEIVED.put("overridden", token);
      }

      @Nested
      class Deeper {

        @Test
        void inheritsFromTheNearest(@AuthToken String token) {
          RECEIVED.put("nearest", token);
        }
      }
    }

    @Nested
    @AuthSessionEnabled(false)
    class Disabled {

      @Test
      void hasNoToken(@AuthToken String token) {
        RECEIVED.put("nested off", token);
      }
    }
  }

  @Tag("fixture")
  @ExtendWith(AuthSessionExtension.class)
  @AuthUser("reader")
  static class BaseCase {

    @Test
    void inherits(@AuthToken String token) {
      RECEIVED.put("derived", token);
    }
  }

  @Tag("fixture")
  static class DerivedCase extends BaseCase {}

  @Tag("fixture")
  @ExtendWith(AuthSessionExtension.class)
  @AuthSessionEnabled(false)
  static class DisabledCase {

    @Test
    void isOff(@AuthToken String token) {
      RECEIVED.put("off", token);
    }

    @Test
    @AuthUser("admin")
    void staysOffForNamedUser(@AuthToken("reader") String token) {
      RECEIVED.put("named", token);
    }

    @Test
    @AuthSessionEnabled
    void isOnAgain(@AuthToken String token) {
      RECEIVED.put("on", token);
    }

    @Nested
    class Inheriting {

      @Test
      void isOff(@AuthToken String token) {
        RECEIVED.put("nested", token);
      }
    }
  }

  @ExtendWith(AuthSessionExtension.class)
  @AuthUser("reader")
  @Target(ElementType.TYPE)
  @Retention(RetentionPolicy.RUNTIME)
  private @interface MovieApiTest {}

  @AuthUser("admin")
  @Target(ElementType.METHOD)
  @Retention(RetentionPolicy.RUNTIME)
  private @interface AsAdmin {}

  @AuthSessionEnabled(false)
  @Target(ElementType.METHOD)
  @Retention(RetentionPolicy.RUNTIME)
  private @interface Anonymous {}

  @AuthToken("admin")
  @Target(ElementType.PARAMETER)
  @Retention(RetentionPolicy.RUNTIME)
  private @interface AdminToken {}

  @Tag("fixture")
  @MovieApiTest
  static class ComposedCase {

    @Test
    void ofClass(@AuthToken String token) {
      RECEIVED.put("class", token);
    }

    @Test
    @AsAdmin
    void ofMethod(@AuthToken String token) {
      RECEIVED.put("method", token);
    }

    @Test
    void ofParameter(@AdminToken String token) {
      RECEIVED.put("parameter", token);
    }

    @Test
    @Anonymous
    void withoutAuth(@AuthToken String token) {
      RECEIVED.put("off", token);
    }
  }

  @Tag("fixture")
  @ExtendWith(AuthSessionExtension.class)
  @AuthUser("reader")
  static class LifecycleCase {

    LifecycleCase(@AuthToken String token) {
      RECEIVED.put("constructor", token);
    }

    @BeforeAll
    static void beforeAll(@AuthToken String token) {
      RECEIVED.put("before all", token);
    }

    @BeforeEach
    void beforeEach(@AuthToken String token) {
      RECEIVED.put("before each", token);
    }

    @BeforeEach
    @AuthUser("owner")
    void beforeEachAsOwner(@AuthToken String token) {
      RECEIVED.put("before each with own user", token);
    }

    @Test
    @AuthUser("admin")
    void runs(@AuthToken String token) {
      RECEIVED.put("test", token);
    }
  }

  @Tag("fixture")
  @ExtendWith(AuthSessionExtension.class)
  @TestInstance(TestInstance.Lifecycle.PER_CLASS)
  @AuthUser("reader")
  static class SharedInstanceCase {

    SharedInstanceCase(@AuthToken String token) {
      RECEIVED.put("shared constructor", token);
    }

    @Test
    @AuthUser("admin")
    void runs() {
      assertThat(RECEIVED).containsKey("shared constructor");
    }
  }

  @Tag("fixture")
  @ExtendWith(AuthSessionExtension.class)
  static class ParameterizedCase {

    @ParameterizedTest
    @ValueSource(strings = {"one", "two"})
    @AuthUser("admin")
    void runs(String argument, @AuthToken String token) {
      RECEIVED.put(argument, token);
    }
  }

  @Tag("fixture")
  @ExtendWith(AuthSessionExtension.class)
  static class NamedCase {

    @Test
    void runs(@AuthToken("admin") String token) {
      RECEIVED.put("named", token);
    }
  }

  @Tag("fixture")
  @ExtendWith(AuthSessionExtension.class)
  static class DisposalCase {

    @Test
    void runs(@AuthToken("admin") String token) {
      assertThat(token).isEqualTo("token-admin");
    }

    // The end of the run closes every context, so only a check during the run proves anything.
    @AfterEach
    void checkContext() {
      assertThatThrownBy(() -> LOGIN_CONTEXTS.get(0).get("/movies"))
          .isInstanceOf(PlaywrightException.class)
          .hasMessageContaining("closed");
      RECEIVED.put("disposed", "");
    }
  }

  @Tag("fixture")
  @ExtendWith(AuthSessionExtension.class)
  static class OnlyDisabledCase {

    @Test
    @AuthSessionEnabled(false)
    void runs(@AuthToken String token) {
      assertThat(token).isEmpty();
    }
  }

  @Tag("fixture")
  @ExtendWith(AuthSessionExtension.class)
  static class WrongTypeCase {

    @Test
    void runs(@AuthToken StorageState state) {
      assertThat(state).isNull();
    }
  }

  @Tag("fixture")
  @ExtendWith(AuthSessionExtension.class)
  static class FirstParallelCase {

    @Test
    void runs(@AuthToken("admin") String token, @AuthToken String shared) {
      RECEIVED.put("first", token);
      RECEIVED.put("first shared", shared);
    }
  }

  @Tag("fixture")
  @ExtendWith(AuthSessionExtension.class)
  static class SecondParallelCase {

    @Test
    void runs(@AuthToken("reader") String token, @AuthToken String shared) {
      RECEIVED.put("second", token);
      RECEIVED.put("second shared", shared);
    }
  }
}

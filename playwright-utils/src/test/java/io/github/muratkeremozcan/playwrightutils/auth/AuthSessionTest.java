package io.github.muratkeremozcan.playwrightutils.auth;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.InstanceOfAssertFactories.STRING;
import static org.assertj.core.util.Throwables.getStackTrace;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.microsoft.playwright.APIRequest;
import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.RequestOptions;
import io.github.muratkeremozcan.playwrightutils.internal.Logger;
import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

@WireMockTest
@Timeout(30)
class AuthSessionTest {

  private static final AuthOptions ADMIN = AuthOptions.forUser("admin");
  private static final AuthOptions READER = AuthOptions.forUser("reader");

  @TempDir private Path root;

  private final Map<String, String> variables = new HashMap<>();
  private final StubProvider provider = new StubProvider();
  private final List<String> logged = new CopyOnWriteArrayList<>();
  private AuthSession session;

  @BeforeEach
  void setUp() {
    session = sessionFor(provider);
    Loggers.register(recordingLogger());
  }

  @AfterEach
  void restoreConsole() {
    Loggers.reset();
  }

  @Test
  void takesEverythingAboutAuthenticationFromTheProvider() {
    var custom =
        new StubProvider() {
          @Override
          public String environment(AuthOptions requested) {
            return "env-" + requested.environment().orElseThrow();
          }

          @Override
          public String user(AuthOptions requested) {
            return "user-" + requested.user().orElseThrow();
          }
        };
    var customSession = sessionFor(custom);
    var options = AuthOptions.builder().environment("qa").user("admin").build();

    var first = customSession.token(options);
    var second = customSession.token(options);

    assertThat(custom.logins)
        .containsExactly(new LoginContext("env-qa", "user-admin", Optional.empty()));
    assertThat(custom.extracted).containsOnly("secret-user-admin-1").hasSize(2);
    assertThat(custom.checked).containsExactly("secret-user-admin-1");
    assertThat(List.of(first, second)).containsOnly("secret-user-admin-1");
    assertThat(root.resolve("env-qa/user-admin/storage-state.json")).exists();
  }

  @Test
  void namesTheSetupCallUntilProviderIsConfigured() throws Exception {
    // The configuration is global and has no reset, so an untouched copy comes from a new loader.
    try (var loader = new IsolatedLoader()) {
      var isolated = loader.loadClass(AuthSession.class.getName());

      assertThatThrownBy(() -> isolated.getMethod("configured").invoke(null))
          .cause()
          .hasMessageContaining("AuthSession.configure(provider)");
    }

    AuthSession.configure(session);
    assertThat(AuthSession.configured()).isSameAs(session);
    AuthSession.configure(provider);
    assertThat(AuthSession.configured()).isNotNull().isNotSameAs(session);
  }

  @Test
  void storesEachUserInTheirOwnFile() throws IOException {
    session.token(ADMIN);
    session.token(READER);
    session.token(AuthOptions.builder().environment("staging").user("admin").build());
    session.token(AuthOptions.defaults());

    assertThat(storedToken("local/admin")).isEqualTo("secret-admin-1");
    assertThat(storedToken("local/reader")).isEqualTo("secret-reader-2");
    assertThat(storedToken("staging/admin")).isEqualTo("secret-admin-3");
    assertThat(storedToken("local/default")).isEqualTo("secret-default-4");
  }

  @Test
  void takesTheEnvironmentFromTheVariableUnlessTheCallerNamesOne() throws IOException {
    session.token(ADMIN);
    variables.put("TEST_ENV", " ");
    session.token(ADMIN);
    assertThat(provider.logins).hasSize(1);

    variables.put("TEST_ENV", "staging");
    session.token(ADMIN);
    session.token(AuthOptions.builder().environment("qa").user("admin").build());

    assertThat(storedToken("local/admin")).isEqualTo("secret-admin-1");
    assertThat(storedToken("staging/admin")).isEqualTo("secret-admin-2");
    assertThat(storedToken("qa/admin")).isEqualTo("secret-admin-3");
    assertThat(session.clearToken(ADMIN)).isTrue();
    assertThat(root.resolve("staging/admin/storage-state.json")).doesNotExist();
    assertThat(root.resolve("local/admin/storage-state.json")).exists();
  }

  @Test
  void opensRequestContextOnlyForLogin() {
    var cause = new IllegalStateException("no driver");

    assertThatThrownBy(() -> session.token(() -> failToOpen(cause), ADMIN))
        .isInstanceOf(AuthSessionException.class)
        .hasMessageContainingAll("admin", "local")
        .hasCause(cause);

    session.token(ADMIN);
    assertThat(session.token(() -> failToOpen(cause), ADMIN)).isEqualTo("secret-admin-1");
  }

  @Test
  void reusesValidTokenEvenInAnotherSession() {
    var first = session.token(ADMIN);

    assertThat(session.token(ADMIN)).isEqualTo(first);
    var other = new StubProvider();
    assertThat(sessionFor(other).token(ADMIN)).isEqualTo(first);
    assertThat(sessionFor(other).storageState(ADMIN).cookie(StubProvider.COOKIE)).contains(first);
    assertThat(provider.logins).hasSize(1);
    assertThat(other.logins).isEmpty();
  }

  @Test
  void replacesAnExpiredTokenWithOneLogin() throws IOException {
    provider.expired.add(session.token(ADMIN));

    assertThat(session.token(ADMIN)).isEqualTo("secret-admin-2");
    assertThat(session.token(ADMIN)).isEqualTo("secret-admin-2");
    assertThat(provider.logins).hasSize(2);
    assertThat(storedToken("local/admin")).isEqualTo("secret-admin-2");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "secret-text",
        "{\"cookies\": [{\"name\": \"app-jwt\", \"value\": \"secret",
        "[]",
        "{\"cookies\": [], \"origins\": []}",
        "{\"cookies\": [{\"name\": \"app-jwt\", \"value\": \"\"}]}"
      })
  void replacesFileWithoutTokenWithOneLogin(String content) throws IOException {
    var folder = Files.createDirectories(root.resolve("local/admin"));
    Files.writeString(folder.resolve("storage-state.json"), content);

    assertThat(session.token(ADMIN)).isEqualTo("secret-admin-1");
    assertThat(session.token(ADMIN)).isEqualTo("secret-admin-1");
    assertThat(provider.logins).hasSize(1);
    assertThat(storedToken("local/admin")).isEqualTo("secret-admin-1");
    assertNothingSecretLogged();
  }

  @Test
  void replacesTokenThatTheProviderCannotCheck() {
    assertRenewedWhenTheCheckFails(AuthSessionTest::failToRead);
  }

  @Test
  void replacesTokenThatFailsAnAssertionInTheProvider() {
    assertRenewedWhenTheCheckFails(AuthSessionTest::failExpiryAssertion);
  }

  private static boolean failToRead(String token) {
    throw new IllegalStateException("cannot decode " + token);
  }

  private static boolean failExpiryAssertion(String token) {
    throw new AssertionError("bad " + token);
  }

  private void assertRenewedWhenTheCheckFails(Predicate<String> check) {
    session.token(ADMIN);
    var failing =
        new StubProvider() {
          @Override
          public boolean isExpired(String token) {
            return check.test(token);
          }
        };

    assertThat(sessionFor(failing).token(ADMIN)).isEqualTo("secret-admin-1");
    assertThat(failing.logins).hasSize(1);
    assertNothingSecretLogged();
  }

  @Test
  void logsInOnceForTwentyParallelRequests() throws Exception {
    var allAsking = new CountDownLatch(20);
    var slow =
        new StubProvider() {
          @Override
          public StorageState login(LoginContext context) throws Exception {
            // Holds the first login open until every thread has started to ask.
            assertThat(allAsking.await(10, TimeUnit.SECONDS)).isTrue();
            return super.login(context);
          }
        };

    var tokens =
        inParallel(
            20,
            () -> {
              allAsking.countDown();
              // Separate sessions, because parallel test classes may each build their own.
              return sessionFor(slow).token(ADMIN);
            });

    assertThat(tokens).hasSize(20).containsOnly("secret-admin-1");
    assertThat(slow.logins).hasSize(1);
  }

  @Test
  void letsDifferentUsersLogInAtTheSameTime() throws Exception {
    var bothLoggingIn = new CyclicBarrier(2);
    var meeting =
        new StubProvider() {
          @Override
          public StorageState login(LoginContext context) throws Exception {
            bothLoggingIn.await(10, TimeUnit.SECONDS);
            return StorageState.ofCookie(COOKIE, "secret-" + context.user(), "localhost");
          }
        };
    var users = new CopyOnWriteArrayList<>(List.of(ADMIN, READER));

    var tokens = inParallel(2, () -> sessionFor(meeting).token(users.remove(0)));

    assertThat(tokens).containsExactlyInAnyOrder("secret-admin", "secret-reader");
  }

  @Test
  void sharesTheLockWhenTheFolderIsReachedThroughLink() throws Exception {
    var link = Files.createSymbolicLink(root.resolve("link"), Files.createDirectory(dir("real")));
    var asking = new CountDownLatch(2);
    var slow =
        new StubProvider() {
          @Override
          public StorageState login(LoginContext context) throws Exception {
            assertThat(asking.await(10, TimeUnit.SECONDS)).isTrue();
            return super.login(context);
          }
        };
    var paths = new CopyOnWriteArrayList<>(List.of(link, dir("real")));

    var tokens =
        inParallel(
            2,
            () -> {
              var path = paths.remove(0);
              asking.countDown();
              return AuthSession.builder(slow).storageDir(path).build().token(ADMIN);
            });

    assertThat(tokens).containsOnly("secret-admin-1");
    assertThat(slow.logins).hasSize(1);
  }

  @Test
  void clearsOnlyTheNamedUser() {
    session.token(ADMIN);
    session.token(READER);

    assertThat(session.clearToken(ADMIN)).isTrue();

    assertThat(root.resolve("local/admin/storage-state.json")).doesNotExist();
    assertThat(session.token(READER)).isEqualTo("secret-reader-2");
    assertThat(session.token(ADMIN)).isEqualTo("secret-admin-3");
  }

  @Test
  void clearsNothingWhenNothingIsStored() {
    assertThat(session.clearToken(ADMIN)).isFalse();
    assertThat(root).isEmptyDirectory();
  }

  @ParameterizedTest
  @CsvSource({
    "../../outside, ..%2F..%2Foutside",
    ".., .%2E",
    "., %2E",
    "/etc, %2Fetc",
    "a\\b, a%5Cb",
    "team/admin, team%2Fadmin",
    "team%2Fadmin, team%252Fadmin",
    "jane.doe+qa@example.com, jane.doe+qa@example.com",
    "José, Jos%C3%A9"
  })
  void keepsEveryNameInsideOneFolder(String name, String folder) throws IOException {
    session.token(AuthOptions.builder().environment(name).user(name).build());

    try (var files = Files.walk(root)) {
      assertThat(files.filter(path -> path.endsWith("storage-state.json")))
          .containsExactly(root.resolve(folder).resolve(folder).resolve("storage-state.json"));
    }
    assertThat(root.getParent().resolve("outside")).doesNotExist();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " "})
  void rejectsBlankName(String name) {
    assertThatThrownBy(() -> session.token(AuthOptions.forUser(name)))
        .isInstanceOf(AuthSessionException.class)
        .hasMessageContaining("blank user");
    assertThatThrownBy(
            () -> session.clearToken(AuthOptions.builder().environment(name).user("a").build()))
        .isInstanceOf(AuthSessionException.class)
        .hasMessageContaining("blank environment");
  }

  @Test
  void neverSharesTokenBetweenNamesThatDifferInCase() {
    session.token(ADMIN);
    assumeTrue(Files.exists(root.resolve("local/ADMIN")), "the file system ignores case");

    assertThatThrownBy(() -> session.token(AuthOptions.forUser("Admin")))
        .isInstanceOf(AuthSessionException.class)
        .hasMessageContaining("differ only in case");
    assertThatThrownBy(() -> session.clearToken(AuthOptions.forUser("Admin")))
        .isInstanceOf(AuthSessionException.class);
    assertThat(session.token(ADMIN)).isEqualTo("secret-admin-1");
  }

  @Test
  void letsOnlyTheOwnerReadTheFiles() throws IOException {
    assumeTrue(root.getFileSystem().supportedFileAttributeViews().contains("posix"));
    var folder = root.resolve("local/admin");
    Files.createDirectories(folder);
    var file = Files.writeString(folder.resolve("storage-state.json"), "old");
    Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-r--r--"));

    session.token(ADMIN);
    session.token(READER);

    assertThat(permissions(file)).isEqualTo("rw-------");
    assertThat(permissions(folder.resolve("session.lock"))).isEqualTo("rw-------");
    assertThat(permissions(root.resolve("local/reader"))).isEqualTo("rwx------");
  }

  @Test
  void removesWhatCrashedWriteLeftBehind() throws IOException {
    session.token(ADMIN);
    var leftover = root.resolve("local/admin/session.tmp");
    Files.writeString(leftover, "{\"cook");
    provider.expired.add("secret-admin-1");

    assertThat(session.token(ADMIN)).isEqualTo("secret-admin-2");
    assertThat(leftover).doesNotExist();

    Files.writeString(leftover, "{\"cook");
    session.clearToken(ADMIN);
    assertThat(leftover).doesNotExist();
  }

  @Test
  void namesUserAndEnvironmentWhenTheLoginFails() {
    var cause = new IOException("connection refused");
    var failing =
        sessionFor(
            new StubProvider() {
              @Override
              public StorageState login(LoginContext context) throws IOException {
                throw cause;
              }
            });

    assertThatThrownBy(() -> failing.token(ADMIN))
        .isInstanceOf(AuthSessionException.class)
        .hasMessageContainingAll("admin", "local")
        .hasCause(cause);
    assertThat(root.resolve("local/admin/storage-state.json")).doesNotExist();
    assertThat(session.token(ADMIN)).isEqualTo("secret-admin-1");
  }

  @Test
  void failsWhenTheLoginResultHoldsNoToken() {
    var empty =
        sessionFor(
            new StubProvider() {
              @Override
              public StorageState login(LoginContext context) {
                return StorageState.ofCookie("other", "secret", "localhost");
              }
            });

    assertThatThrownBy(() -> empty.token(ADMIN))
        .isInstanceOf(AuthSessionException.class)
        .hasMessageContainingAll("no token", "admin", "local")
        .hasMessageNotContaining("secret");
    assertThat(root.resolve("local/admin/storage-state.json")).doesNotExist();
  }

  @Test
  void hidesTheMessageOfProviderThatCannotReadItsOwnLogin() {
    assertExtractionFailure(AuthSessionTest::failToDecode, "IllegalStateException");
  }

  private static Optional<String> failToDecode(StorageState state) {
    throw new IllegalStateException(
        "cannot decode " + state.cookie(StubProvider.COOKIE).orElseThrow());
  }

  @Test
  void hidesTheMessageOfFailedAssertionInTheProvider() {
    assertExtractionFailure(AuthSessionTest::failToAssert, "AssertionError");
  }

  private static Optional<String> failToAssert(StorageState state) {
    throw new AssertionError("bad " + state.cookie(StubProvider.COOKIE).orElseThrow());
  }

  @Test
  void namesUserAndEnvironmentWhenTheProviderExtractsNull() {
    Map<StorageState, Optional<String>> nothing = Map.of();
    assertExtractionFailure(nothing::get, "NullPointerException");
  }

  private void assertExtractionFailure(
      Function<StorageState, Optional<String>> extraction, String failureName) {
    var failing =
        sessionFor(
            new StubProvider() {
              @Override
              public Optional<String> extractToken(StorageState storageState) {
                return extraction.apply(storageState);
              }
            });

    assertThatThrownBy(() -> failing.token(ADMIN))
        .isInstanceOf(AuthSessionException.class)
        .hasMessageContainingAll("admin", "local", failureName)
        .hasNoCause()
        .hasNoSuppressedExceptions()
        .extracting(failure -> getStackTrace(failure), STRING)
        .doesNotContain("secret");
    assertThat(root.resolve("local/admin/storage-state.json")).doesNotExist();
    assertNothingSecretLogged();
  }

  @Test
  void letsLoginUseAnotherUsersTokenButNotItsOwn() {
    var nested =
        new StubProvider() {
          private String helper = "reader";

          @Override
          public StorageState login(LoginContext context) throws Exception {
            if (ADMIN.user().orElseThrow().equals(context.user())) {
              sessionFor(this).token(AuthOptions.forUser(helper));
            }
            return super.login(context);
          }
        };

    assertThat(sessionFor(nested).token(ADMIN)).isEqualTo("secret-admin-2");

    sessionFor(nested).clearToken(ADMIN);
    nested.helper = "admin";
    assertThatThrownBy(() -> sessionFor(nested).token(ADMIN))
        .isInstanceOf(AuthSessionException.class)
        .rootCause()
        .hasMessageContaining("asked for the token it is meant to create");
  }

  @Test
  void stopsWaitingWhenInterrupted() throws Exception {
    var loggingIn = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var slow =
        new StubProvider() {
          @Override
          public StorageState login(LoginContext context) throws Exception {
            loggingIn.countDown();
            release.await();
            return super.login(context);
          }
        };
    final var first = CompletableFuture.supplyAsync(() -> sessionFor(slow).token(ADMIN));
    loggingIn.await();

    Thread.currentThread().interrupt();
    assertThatThrownBy(() -> sessionFor(slow).token(ADMIN))
        .isInstanceOf(AuthSessionException.class)
        .hasMessageContaining("Interrupted");
    assertThat(Thread.interrupted()).isTrue();

    release.countDown();
    assertThat(first.get()).isEqualTo("secret-admin-1");
  }

  @Test
  void neverLogsTokenValue() {
    provider.expired.add(session.token(ADMIN));
    session.token(ADMIN);
    session.clearToken(ADMIN);

    assertThat(logged).isNotEmpty();
    assertNothingSecretLogged();
  }

  @Test
  void logsInThroughTheCallersRequestContextAndStoresStateThatPlaywrightLoads(
      WireMockRuntimeInfo server) {
    var wireMock = server.getWireMock();
    wireMock.register(
        post("/login").willReturn(ok().withHeader("Set-Cookie", "app-jwt=secret-jwt; Path=/")));
    wireMock.register(get("/movies").willReturn(ok()));
    var http =
        sessionFor(
            new StubProvider() {
              @Override
              public StorageState login(LoginContext context) {
                var request = context.apiRequest().orElseThrow();
                request.post("/login", RequestOptions.create().setData(context.user()));
                return StorageState.parse(request.storageState());
              }
            });
    var baseUrl = "http://localhost:" + server.getHttpPort();

    try (var playwright = Playwright.create()) {
      var request =
          playwright.request().newContext(new APIRequest.NewContextOptions().setBaseURL(baseUrl));
      assertThat(http.token(request)).isEqualTo("secret-jwt");
      assertThat(http.token(request, AuthOptions.defaults())).isEqualTo("secret-jwt");

      var state = http.storageState(request, AuthOptions.defaults()).json();
      var authenticated =
          playwright
              .request()
              .newContext(
                  new APIRequest.NewContextOptions().setBaseURL(baseUrl).setStorageState(state));
      authenticated.get("/movies");
    }

    wireMock.verifyThat(1, postRequestedFor(urlEqualTo("/login")));
    wireMock.verifyThat(
        getRequestedFor(urlEqualTo("/movies")).withCookie("app-jwt", equalTo("secret-jwt")));
  }

  private AuthSession sessionFor(AuthProvider anyProvider) {
    return AuthSession.builder(anyProvider)
        .storageDir(root)
        .environmentVariables(variables::get)
        .build();
  }

  private static APIRequestContext failToOpen(RuntimeException cause) {
    throw cause;
  }

  private Path dir(String name) {
    return root.resolve(name);
  }

  private String storedToken(String folder) throws IOException {
    var json = Files.readString(root.resolve(folder).resolve("storage-state.json"));
    return JsonMapper.shared().readTree(json).at("/cookies/0/value").stringValue();
  }

  private void assertNothingSecretLogged() {
    assertThat(logged).noneMatch(message -> message.contains("secret"));
  }

  private static String permissions(Path path) throws IOException {
    return PosixFilePermissions.toString(Files.getPosixFilePermissions(path));
  }

  private static <T> List<T> inParallel(int threads, Callable<T> task) throws Exception {
    var executor = Executors.newFixedThreadPool(threads);
    try {
      List<Future<T>> futures = new ArrayList<>();
      for (int i = 0; i < threads; i++) {
        futures.add(executor.submit(task));
      }
      List<T> results = new ArrayList<>();
      for (var future : futures) {
        results.add(future.get(20, TimeUnit.SECONDS));
      }
      return results;
    } catch (ExecutionException e) {
      throw new AssertionError("A parallel request failed", e);
    } finally {
      executor.shutdownNow();
    }
  }

  private Logger recordingLogger() {
    return (Logger)
        Proxy.newProxyInstance(
            Logger.class.getClassLoader(),
            new Class<?>[] {Logger.class},
            (proxy, method, arguments) -> {
              logged.add((String) arguments[0]);
              return null;
            });
  }
}

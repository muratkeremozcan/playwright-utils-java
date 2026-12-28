# Auth session

Log in once per environment and user, and reuse the token until it expires. Tokens live on disk, so the next run reuses them too. Any number of threads and processes can ask for the same token at the same time: one of them logs in, and the others wait for its result.

You tell the library how your application authenticates by writing one provider.

## Write a provider

```java
import com.microsoft.playwright.options.RequestOptions;
import io.github.muratkeremozcan.playwrightutils.auth.AuthProvider;
import io.github.muratkeremozcan.playwrightutils.auth.LoginContext;
import io.github.muratkeremozcan.playwrightutils.auth.StorageState;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import tools.jackson.databind.json.JsonMapper;

class MovieAuthProvider implements AuthProvider {

  @Override
  public StorageState login(LoginContext context) {
    var request = context.apiRequest().orElseThrow();
    var response =
        request.post(
            "/auth/login", RequestOptions.create().setData(Map.of("username", context.user())));
    if (!response.ok()) {
      throw new IllegalStateException("The login answered " + response.status());
    }
    return StorageState.parse(request.storageState());
  }

  @Override
  public Optional<String> extractToken(StorageState storageState) {
    return storageState.cookie("app-jwt");
  }

  @Override
  public boolean isExpired(String token) {
    var claims = Base64.getUrlDecoder().decode(token.split("\\.")[1]);
    var expiry = JsonMapper.shared().readTree(claims).path("exp").longValue();
    return Instant.now().plusSeconds(30).getEpochSecond() >= expiry;
  }
}
```

| Method | Purpose |
| --- | --- |
| `login` | Logs in and returns the storage state to keep. `LoginContext` holds the environment, the user and the caller's `APIRequestContext`, if there is one |
| `extractToken` | Finds the raw token in a storage state |
| `isExpired` | Tells whether a token can no longer be used. Return `false` for tokens that never expire |
| `environment` | Optional. Resolves the environment. Default: the requested one, or `local`. `TEST_ENV` counts as requested when the caller names none |
| `user` | Optional. Resolves the user. Default: the requested one, or `default` |

Parallel tests share one provider, so keep it free of mutable state.

A storage state is Playwright's JSON for cookies and local storage. Build one in either way:

- `StorageState.parse(request.storageState())` when the login sets a cookie.
- `StorageState.ofCookie("auth-token", token, "localhost")` when the token arrives in the response body. The cookie is marked secure, so Playwright sends it over HTTPS and to `localhost`.

Read one with `cookie(name)`, `localStorage(name)` and `json()`.

## Plain use

```java
import com.microsoft.playwright.APIRequest;
import com.microsoft.playwright.Playwright;
import io.github.muratkeremozcan.playwrightutils.auth.AuthOptions;
import io.github.muratkeremozcan.playwrightutils.auth.AuthSession;

class PlainUse {

  public static void main(String[] args) {
    var session = AuthSession.builder(new MovieAuthProvider()).build();

    try (var playwright = Playwright.create()) {
      var baseUrl = new APIRequest.NewContextOptions().setBaseURL("http://localhost:3001");
      var request = playwright.request().newContext(baseUrl);

      String token = session.token(request);

      var adminRequest = playwright.request().newContext(baseUrl);
      String adminToken = session.token(adminRequest, AuthOptions.forUser("admin"));

      session.clearToken(AuthOptions.forUser("admin"));
    }
  }
}
```

Give each user's login its own request context. Cookies from an earlier login stay in a context, and `request.storageState()` returns all of them.

If your provider logs in without Playwright, leave the request context out: `session.token(AuthOptions.forUser("admin"))`.

To send requests as a user, load the storage state into a new context:

```java
var state = session.storageState(adminRequest, AuthOptions.forUser("admin"));
var asAdmin =
    playwright.request().newContext(baseUrl.setStorageState(state.json()));
```

## JUnit use

Configure the session once, before the first test asks for a token. Register `AuthSessionExtension`, then annotate a `String` parameter with `@AuthToken`:

```java
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.muratkeremozcan.playwrightutils.auth.AuthSession;
import io.github.muratkeremozcan.playwrightutils.auth.AuthSessionEnabled;
import io.github.muratkeremozcan.playwrightutils.auth.AuthSessionExtension;
import io.github.muratkeremozcan.playwrightutils.auth.AuthToken;
import io.github.muratkeremozcan.playwrightutils.auth.AuthUser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(AuthSessionExtension.class)
class MovieTest {

  @BeforeAll
  static void configureAuth() {
    AuthSession.configure(new MovieAuthProvider());
  }

  @Test
  void asTheDefaultUser(@AuthToken String token) {
    assertFalse(token.isEmpty());
  }

  @Test
  @AuthUser("admin")
  void asAdmin(@AuthToken String token) {
    assertFalse(token.isEmpty());
  }

  @Test
  void asTwoUsers(@AuthToken("admin") String admin, @AuthToken("reader") String reader) {
    assertNotEquals(admin, reader);
  }

  @Test
  @AuthSessionEnabled(false)
  void withoutAuth(@AuthToken String token) {
    assertTrue(token.isEmpty());
  }
}
```

| Annotation | Goes on | Effect |
| --- | --- | --- |
| `@AuthToken` | A `String` parameter of a test, a lifecycle method or a constructor | Injects a token. `@AuthToken("admin")` names the user |
| `@AuthUser("admin")` | A class or method | Names the user of each parameter that names none itself |
| `@AuthSessionEnabled(false)` | A class or method | Injects an empty string without a login. This also holds for parameters that name a user. It needs no provider |

The closest annotation wins: parameter, method, class, enclosing class, then the provider's default. A method can turn auth back on with `@AuthSessionEnabled`. Subclasses and `@Nested` classes inherit the annotations.

A constructor or `@BeforeEach` parameter gets the user of the test about to run, unless the `@BeforeEach` method has its own annotation. A `@BeforeAll` parameter gets the user of the class, and so does the constructor of a class with one instance for all tests.

### The login's request context

When a login is needed, `context.apiRequest()` in your provider holds a new request context without cookies. The extension disposes it after the login. A stored token starts no Playwright.

The base URL comes from the JUnit configuration parameter `playwright-utils.base-url`, then from the environment variable `BASE_URL`. If neither is set, use full URLs in your login.

### Compose your own annotations

Put the extensions your tests need into one annotation. The auth annotations work inside it too:

```java
import io.github.muratkeremozcan.playwrightutils.api.ApiRequestExtension;
import io.github.muratkeremozcan.playwrightutils.auth.AuthSessionExtension;
import io.github.muratkeremozcan.playwrightutils.auth.AuthUser;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.extension.ExtendWith;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ExtendWith({ApiRequestExtension.class, AuthSessionExtension.class})
@AuthUser("reader")
@interface MovieApiTest {}
```

```java
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import io.github.muratkeremozcan.playwrightutils.auth.AuthToken;
import org.junit.jupiter.api.Test;

@MovieApiTest
class ReaderTest {

  @Test
  void readsMovies(ApiRequest apiRequest, @AuthToken String token) {
    var response = apiRequest.get("/movies").header("Cookie", "app-jwt=" + token).send();

    assertEquals(200, response.status());
  }
}
```

An annotation that holds `@AuthToken("admin")` works on a parameter in the same way.

## Options

| Option | Default | Set with |
| --- | --- | --- |
| Storage folder | `.auth` in the working directory | `AuthSession.builder(provider).storageDir(path)` |
| Environment | The environment variable `TEST_ENV`, then the provider's choice, which is `local` by default | `AuthOptions.builder().environment("staging")` |
| User | The provider's choice, which is `default` by default | `AuthOptions.forUser("admin")`, `AuthOptions.builder().user("admin")`, or the annotations above |

`TEST_ENV` applies to plain calls and to the extension alike, so one run uses one environment. A blank value counts as unset. Your provider sees it as the requested environment and has the last word.

`AuthSession.configure` accepts a provider, or a session built with your own options.

## Files on disk

```text
.auth/<environment>/<user>/storage-state.json
.auth/<environment>/<user>/session.lock
```

- **The files hold credentials.** Add `.auth/` to `.gitignore`.
- On POSIX file systems, only the owner can read the files and the folders the library creates for environments and users. On Windows they inherit the permissions of the storage folder.
- Each write goes to a temporary file that then replaces the old one, so a crash never leaves half a file.
- `session.lock` stays in place on purpose. The operating system frees the lock when a process ends or crashes.
- Letters, digits and `. _ @ + -` keep their form in folder names. Every other character is percent-encoded, so `team/admin` becomes `team%2Fadmin`. A dot at the end is encoded too.

## Errors

Failures throw `AuthSessionException`. For a parameter, JUnit wraps it, keeps its message and fails the test. Neither its messages nor the library's log lines hold token values. An exception from your own login becomes the cause as it is, so keep secrets out of its message.

| Situation | Result |
| --- | --- |
| No provider configured | Exception that names `AuthSession.configure(provider)` |
| The login throws, or its request context cannot be opened | Exception with the user and environment, and the original as its cause |
| The login result holds no token | Exception with the user and environment. Nothing is stored |
| `extractToken` fails on the login result | Exception with the user, the environment and the class of the failure. Its message is left out, because it could quote the token. Nothing is stored |
| The stored file is corrupt, or your provider fails to check it | A warning, then a new login |
| The environment or user is blank | Exception |
| `@AuthToken` is on a parameter that is no `String` | JUnit's `ParameterResolutionException` |
| Two users differ only in case, on a file system that ignores case | Exception, because they would share one token |
| A login asks for the token it is creating | Exception |
| The thread is interrupted while it waits | Exception. The interrupt flag stays set |

A waiting thread waits as long as the login takes. Set a timeout on the request inside your login.

## Differences from TypeScript

- `login` only logs in. The library does the storing, reusing, renewing and clearing that a TypeScript provider does in `manageAuthToken` and `clearToken`.
- `isExpired` is required.
- `token` returns the raw token, and `storageState` returns what `getAuthToken` returns.
- A process that finds a token locked waits for it. The TypeScript library retries a few times and then goes on without saving.
- The `authToken` fixture is `@AuthToken`, the `authOptions` option is `@AuthUser`, and `authSessionEnabled` is `@AuthSessionEnabled`. One test can take tokens of several users.
- The library reads `TEST_ENV` itself, so your provider does not have to.
- There is no memory cache. Each call reads the file, so it sees what other processes changed.
- Custom token file names, token formatters and retry settings are gone.
- Helpers for browser contexts and pages are left out, because this library supports API tests only.
- The file format and default folders are the same, so both libraries can read each other's tokens. The two do not share a lock: avoid running them at the same time on one storage folder. Names with percent-encoded characters get different folders.

package io.github.muratkeremozcan.playwrightutils.auth;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/** Issues numbered tokens that contain "secret", and records what the library asked for. */
class StubProvider implements AuthProvider {

  static final String COOKIE = "app-jwt";

  final List<LoginContext> logins = new CopyOnWriteArrayList<>();
  final List<String> extracted = new CopyOnWriteArrayList<>();
  final List<String> checked = new CopyOnWriteArrayList<>();
  final List<String> expired = new CopyOnWriteArrayList<>();

  @Override
  public Optional<String> extractToken(StorageState storageState) {
    var token = storageState.cookie(COOKIE);
    token.ifPresent(extracted::add);
    return token;
  }

  @Override
  public boolean isExpired(String token) {
    checked.add(token);
    return expired.contains(token);
  }

  @Override
  public StorageState login(LoginContext context) throws Exception {
    logins.add(context);
    var token = "secret-" + context.user() + "-" + logins.size();
    return StorageState.ofCookie(COOKIE, token, "localhost");
  }
}

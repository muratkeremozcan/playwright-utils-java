package io.github.muratkeremozcan.playwrightutils.auth;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

/**
 * Runs in a JVM of its own, with a temporary working directory and the default storage folder. It
 * records each login in {@code logins-<user>.txt}.
 */
final class AuthSessionProcess {

  static final String LOGGING_IN = "LOGGING IN";
  static final String TOKEN = "TOKEN ";
  static final List<String> USERS = List.of("alice", "bob");

  // Large enough that a write in place would be seen half done.
  private static final String PADDING = "x".repeat(500_000);

  private AuthSessionProcess() {}

  public static void main(String[] arguments) throws Exception {
    switch (arguments[0]) {
      case "ask" -> ask();
      case "renew" -> renew(Integer.parseInt(arguments[1]));
      default -> throw new IllegalArgumentException(arguments[0]);
    }
  }

  /** Asks for one token. A login waits for a line on standard input. */
  private static void ask() {
    var provider =
        new StubProvider() {
          @Override
          public StorageState login(LoginContext context) throws IOException {
            System.out.println(LOGGING_IN);
            if (System.in.read() < 0) {
              throw new IOException("standard input closed");
            }
            return recordLogin(context.user());
          }
        };
    System.out.println(TOKEN + AuthSession.builder(provider).build().token(AuthOptions.defaults()));
  }

  /** Renews the tokens of all users over and over, with two threads for each user. */
  private static void renew(int rounds) throws InterruptedException, ExecutionException {
    var provider =
        new StubProvider() {
          @Override
          public boolean isExpired(String token) {
            return true;
          }

          @Override
          public StorageState login(LoginContext context) throws IOException {
            // Creating the file fails if any other login for this user is under way.
            var busy = Files.createFile(Path.of("busy-" + context.user()));
            var state = recordLogin(context.user());
            Files.delete(busy);
            return state;
          }
        };
    var session = AuthSession.builder(provider).build();
    var executor = Executors.newCachedThreadPool();
    try {
      var tasks =
          Stream.concat(USERS.stream(), USERS.stream())
              .map(user ->
                  executor.submit(() -> {
                    for (int i = 0; i < rounds; i++) {
                      session.token(AuthOptions.forUser(user));
                    }
                  }))
              .toList();
      for (var task : tasks) {
        task.get();
      }
    } finally {
      executor.shutdownNow();
    }
  }

  private static StorageState recordLogin(String user) throws IOException {
    var token = UUID.randomUUID().toString();
    Files.writeString(
        Path.of("logins-" + user + ".txt"),
        token + "\n",
        StandardOpenOption.CREATE,
        StandardOpenOption.APPEND);
    return StorageState.parse(
        """
        {"cookies": [{"name": "app-jwt", "value": "%s"}], "origins": [], "padding": "%s"}\
        """
            .formatted(token, PADDING));
  }
}

package io.github.muratkeremozcan.playwrightutils.log;

import static java.nio.file.StandardOpenOption.APPEND;
import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.TRUNCATE_EXISTING;
import static java.nio.file.StandardOpenOption.WRITE;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

/** Writes entries to one file per test, or to the shared file. */
final class LogFiles {

  private static final String RULE = "=".repeat(80);
  // Leaves room for a suffix within the 255 bytes that file systems allow.
  private static final int MAX_NAME_LENGTH = 150;

  private final ReentrantLock lock = new ReentrantLock();
  private final Map<Owner, LogFile> started = new HashMap<>();
  private final Set<String> taken = new HashSet<>();

  /** Appends the entry to the test's file, or to the shared file when there is no test. */
  void append(Path outputDir, Optional<LoggedTest> test, String entry) throws IOException {
    var root = outputDir.toAbsolutePath().normalize();
    var owner = new Owner(root, test.map(LoggedTest::id).orElse(""));
    lock.lock();
    try {
      var file = started.get(owner);
      if (file == null) {
        file = test.map(it -> claim(root, it)).orElseGet(() -> sharedFile(root));
        // Kept even if the header fails, so the test does not claim another name next time.
        started.put(owner, file);
        start(file, test);
      }
      file.write(entry + "\n", CREATE, APPEND);
    } finally {
      lock.unlock();
    }
  }

  private static LogFile sharedFile(Path root) {
    return new LogFile(today(root), "test-logs.log");
  }

  private static void start(LogFile file, Optional<LoggedTest> test) throws IOException {
    var title = test.map(it -> it.qualifiedClassName() + "." + it.name()).orElse("all tests");
    var header = "%s%nTest: %s%nStarted: %s%n%s%n".formatted(RULE, title, Instant.now(), RULE);
    if (test.isPresent()) {
      file.write(header, CREATE, WRITE, TRUNCATE_EXISTING);
    } else {
      // Another test JVM may be writing to the shared file, so it is never truncated.
      file.write(header, CREATE, APPEND);
    }
  }

  /** Finds a file no other test has, for tests whose names differ only in replaced characters. */
  private LogFile claim(Path root, LoggedTest test) {
    var folder = today(root).resolve(safe(test.qualifiedClassName()));
    var name = safe(test.name());
    var file = new LogFile(folder, name + ".log");
    for (int copy = 2; !taken.add(file.key()); copy++) {
      file = new LogFile(folder, name + "-" + copy + ".log");
    }
    return file;
  }

  private static Path today(Path root) {
    return root.resolve(LocalDate.now(ZoneId.systemDefault()).toString());
  }

  private static String safe(String name) {
    var safe = name.replaceAll("[^a-zA-Z0-9._]+", "-").replaceAll("-$", "");
    return safe.substring(0, Math.min(safe.length(), MAX_NAME_LENGTH));
  }

  private record Owner(Path root, String testId) {}

  private record LogFile(Path folder, String name) {

    /** Some file systems ignore case, so names that differ only in case share a key. */
    String key() {
      return folder.resolve(name).toString().toLowerCase(Locale.ROOT);
    }

    void write(String text, OpenOption... options) throws IOException {
      Files.createDirectories(folder);
      Files.writeString(folder.resolve(name), text, options);
    }
  }
}

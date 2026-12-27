package io.github.muratkeremozcan.playwrightutils.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muratkeremozcan.playwrightutils.log.FeatureLogger;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class LoggersTest {

  @AfterEach
  void restoreDefault() {
    Loggers.reset();
  }

  @Test
  void printsEveryLevelToStandardOutputWhenNothingIsRegistered() {
    var console = Loggers.firstOrConsole(List.of());

    var output = captureOutput(() -> logEveryLevel(console));

    assertThat(output.lines())
        .containsExactly("info", "step", "success", "warning", "error", "debug");
  }

  @Test
  void sendsMessagesOnlyToTheRegisteredLogger() {
    List<String> received = new ArrayList<>();
    Loggers.register(recordingLogger(received));

    var output = captureOutput(() -> logEveryLevel(Loggers.get()));

    assertThat(received).containsExactly("info", "step", "success", "warning", "error", "debug");
    assertThat(output).isEmpty();
  }

  @Test
  void usesTheLogPackageByDefaultAndAgainAfterReset() {
    assertThat(Loggers.get()).isInstanceOf(FeatureLogger.class);

    Loggers.register(recordingLogger(new ArrayList<>()));
    Loggers.reset();

    assertThat(Loggers.get()).isInstanceOf(FeatureLogger.class);
  }

  private static void logEveryLevel(Logger logger) {
    logger.info("info");
    logger.step("step");
    logger.success("success");
    logger.warning("warning");
    logger.error("error");
    logger.debug("debug");
  }

  private static Logger recordingLogger(List<String> received) {
    return (Logger)
        Proxy.newProxyInstance(
            Logger.class.getClassLoader(),
            new Class<?>[] {Logger.class},
            (proxy, method, arguments) -> {
              assertThat(arguments[0]).isEqualTo(method.getName());
              received.add((String) arguments[0]);
              return null;
            });
  }

  private static String captureOutput(Runnable action) {
    var original = System.out;
    var captured = new ByteArrayOutputStream();
    System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
    try {
      action.run();
    } finally {
      System.setOut(original);
    }
    return captured.toString(StandardCharsets.UTF_8);
  }
}

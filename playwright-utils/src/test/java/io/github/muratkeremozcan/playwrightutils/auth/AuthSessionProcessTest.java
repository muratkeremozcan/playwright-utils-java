package io.github.muratkeremozcan.playwrightutils.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class AuthSessionProcessTest {

  @TempDir private Path workingDirectory;

  private final List<Process> processes = new ArrayList<>();

  @AfterEach
  void stopProcesses() {
    processes.forEach(Process::destroyForcibly);
  }

  @Test
  void waitsForTheLoginOfAnotherProcessAndReusesItsToken() throws IOException {
    var first = start("ask");
    awaitLine(first.inputReader(), AuthSessionProcess.LOGGING_IN);
    var second = start("ask");
    awaitLine(second.inputReader(), "Waiting for another process");

    letLogin(first);

    var token = awaitLine(first.inputReader(), AuthSessionProcess.TOKEN);
    assertThat(awaitLine(second.inputReader(), AuthSessionProcess.TOKEN)).isEqualTo(token);
    assertThat(logins("default")).hasSize(1);
    assertThat(token).endsWith(logins("default").get(0)).endsWith(storedToken("default"));
  }

  @Test
  void takesOverWhenTheProcessThatLogsInIsKilled() throws Exception {
    var first = start("ask");
    awaitLine(first.inputReader(), AuthSessionProcess.LOGGING_IN);
    var second = start("ask");
    awaitLine(second.inputReader(), "Waiting for another process");

    first.destroyForcibly().waitFor();

    awaitLine(second.inputReader(), AuthSessionProcess.LOGGING_IN);
    letLogin(second);
    assertThat(awaitLine(second.inputReader(), AuthSessionProcess.TOKEN))
        .endsWith(storedToken("default"));
  }

  @Test
  void readsTheEnvironmentVariableOfTheProcess() throws IOException {
    var process = startIn(Optional.of("staging"), "ask");
    letLogin(process);

    awaitLine(process.inputReader(), AuthSessionProcess.TOKEN);

    assertThat(workingDirectory.resolve(".auth/staging/default/storage-state.json")).exists();
    assertThat(workingDirectory.resolve(".auth/local")).doesNotExist();
  }

  @Test
  void keepsEveryFileWholeWhileTwoProcessesRenewTheSameTokens() throws Exception {
    var rounds = 10;
    var both = List.of(start("renew", "" + rounds), start("renew", "" + rounds));

    assertThat(readWithoutLockWhileRunning(both)).isPositive();

    assertThat(both).allSatisfy(process -> endedWithoutTrouble(process));
    assertThat(AuthSessionProcess.USERS)
        .allSatisfy(user -> {
          var logins = logins(user);
          // Two processes with two threads each.
          assertThat(logins).hasSize(2 * 2 * rounds);
          assertThat(storedToken(user)).isEqualTo(logins.get(logins.size() - 1));
        });
  }

  /** Reads the files as another tool would, fails on a partial one and returns the read count. */
  private int readWithoutLockWhileRunning(List<Process> running) throws IOException {
    var reads = 0;
    while (running.stream().anyMatch(Process::isAlive)) {
      for (var user : AuthSessionProcess.USERS) {
        if (Files.exists(stateFile(user))) {
          assertThat(storedToken(user)).isNotBlank();
          reads++;
        }
      }
    }
    return reads;
  }

  private static void endedWithoutTrouble(Process process) throws InterruptedException {
    var output = process.inputReader().lines().toList();
    assertThat(process.waitFor()).as("output: %s", output).isZero();
    assertThat(output).noneMatch(line -> line.contains("unreadable"));
  }

  private Process start(String... arguments) throws IOException {
    return startIn(Optional.empty(), arguments);
  }

  private Process startIn(Optional<String> testEnvironment, String... arguments)
      throws IOException {
    var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    var command =
        Stream.concat(
                Stream.of(java, "-cp", absoluteClasspath(), AuthSessionProcess.class.getName()),
                Stream.of(arguments))
            .toList();
    var builder =
        new ProcessBuilder(command).directory(workingDirectory.toFile()).redirectErrorStream(true);
    builder.environment().remove("TEST_ENV");
    testEnvironment.ifPresent(name -> builder.environment().put("TEST_ENV", name));
    var process = builder.start();
    processes.add(process);
    return process;
  }

  private static String absoluteClasspath() {
    return Stream.of(System.getProperty("java.class.path").split(File.pathSeparator))
        .map(entry -> Path.of(entry).toAbsolutePath().toString())
        .reduce((left, right) -> left + File.pathSeparator + right)
        .orElseThrow();
  }

  private static void letLogin(Process process) throws IOException {
    var input = process.outputWriter();
    input.write('\n');
    input.flush();
  }

  private static String awaitLine(BufferedReader output, String text) throws IOException {
    List<String> seen = new ArrayList<>();
    for (var line = output.readLine(); line != null; line = output.readLine()) {
      if (line.contains(text)) {
        return line;
      }
      seen.add(line);
    }
    throw new AssertionError("The process ended without '" + text + "': " + seen);
  }

  private Path stateFile(String user) {
    return workingDirectory.resolve(Path.of(".auth", "local", user, "storage-state.json"));
  }

  private String storedToken(String user) throws IOException {
    return JsonMapper.shared()
        .readTree(Files.readString(stateFile(user)))
        .at("/cookies/0/value")
        .stringValue();
  }

  private List<String> logins(String user) throws IOException {
    return Files.readAllLines(workingDirectory.resolve("logins-" + user + ".txt"));
  }
}

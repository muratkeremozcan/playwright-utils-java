package io.github.muratkeremozcan.playwrightutils.internal;

/** Prints every message to standard output, which keeps all levels in order. */
final class ConsoleLogger implements Logger {

  @Override
  public void info(String message) {
    print(message);
  }

  @Override
  public void step(String message) {
    print(message);
  }

  @Override
  public void success(String message) {
    print(message);
  }

  @Override
  public void warning(String message) {
    print(message);
  }

  @Override
  public void error(String message) {
    print(message);
  }

  @Override
  public void debug(String message) {
    print(message);
  }

  private static void print(String message) {
    System.out.println(message);
  }
}

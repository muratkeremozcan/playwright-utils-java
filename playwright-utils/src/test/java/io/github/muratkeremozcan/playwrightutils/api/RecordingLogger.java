package io.github.muratkeremozcan.playwrightutils.api;

import io.github.muratkeremozcan.playwrightutils.internal.Logger;
import java.util.ArrayList;
import java.util.List;

/** Keeps the steps and warnings that a test causes. */
class RecordingLogger implements Logger {

  final List<String> steps = new ArrayList<>();
  final List<String> warnings = new ArrayList<>();

  @Override
  public void info(String message) {
    throw new AssertionError("Unexpected info: " + message);
  }

  @Override
  public void step(String message) {
    steps.add(message);
  }

  @Override
  public void success(String message) {
    throw new AssertionError("Unexpected success: " + message);
  }

  @Override
  public void warning(String message) {
    warnings.add(message);
  }

  @Override
  public void error(String message) {
    throw new AssertionError("Unexpected error: " + message);
  }

  @Override
  public void debug(String message) {
    throw new AssertionError("Unexpected debug: " + message);
  }
}

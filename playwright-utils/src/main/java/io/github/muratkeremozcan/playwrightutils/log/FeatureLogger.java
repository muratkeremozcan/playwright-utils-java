package io.github.muratkeremozcan.playwrightutils.log;

import io.github.muratkeremozcan.playwrightutils.internal.Logger;

/** Passes the messages of the other utilities to a {@link Log}. */
record FeatureLogger(Log target) implements Logger {

  @Override
  public void info(String message) {
    target.info(message);
  }

  @Override
  public void step(String message) {
    target.step(message);
  }

  @Override
  public void success(String message) {
    target.success(message);
  }

  @Override
  public void warning(String message) {
    target.warning(message);
  }

  @Override
  public void error(String message) {
    target.error(message);
  }

  @Override
  public void debug(String message) {
    target.debug(message);
  }
}

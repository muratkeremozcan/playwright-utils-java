package io.github.muratkeremozcan.playwrightutils.log;

import io.github.muratkeremozcan.playwrightutils.internal.Logger;

/** Passes the messages of the other utilities to {@link Log#log}. The library finds it itself. */
public final class FeatureLogger implements Logger {

  /** Creates the logger. The service loader calls this. */
  public FeatureLogger() {}

  @Override
  public void info(String message) {
    Log.log.info(message);
  }

  @Override
  public void step(String message) {
    Log.log.step(message);
  }

  @Override
  public void success(String message) {
    Log.log.success(message);
  }

  @Override
  public void warning(String message) {
    Log.log.warning(message);
  }

  @Override
  public void error(String message) {
    Log.log.error(message);
  }

  @Override
  public void debug(String message) {
    Log.log.debug(message);
  }
}

package io.github.muratkeremozcan.playwrightutils.burnin;

import java.util.Objects;

/**
 * A test class that a change can affect.
 *
 * @param module the name of the {@link BurnInModule} that holds the class
 * @param className the fully qualified name of the top-level class
 */
public record AffectedTest(String module, String className) {

  /** Rejects missing values. */
  public AffectedTest {
    Objects.requireNonNull(module, "module");
    Objects.requireNonNull(className, "className");
  }
}

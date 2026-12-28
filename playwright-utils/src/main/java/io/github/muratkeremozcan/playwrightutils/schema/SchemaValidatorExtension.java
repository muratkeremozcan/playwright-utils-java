package io.github.muratkeremozcan.playwrightutils.schema;

import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;

/** Injects a {@link SchemaValidator} into tests, lifecycle methods and constructors. */
public final class SchemaValidatorExtension implements ParameterResolver {

  /** Creates the extension. JUnit calls this. */
  public SchemaValidatorExtension() {
    // A validator has no state, so there is nothing to set up.
  }

  @Override
  public boolean supportsParameter(ParameterContext parameter, ExtensionContext context) {
    return parameter.getParameter().getType() == SchemaValidator.class;
  }

  @Override
  public Object resolveParameter(ParameterContext parameter, ExtensionContext context) {
    return new SchemaValidator();
  }
}

package io.github.muratkeremozcan.playwrightutils.schema;

import static io.github.muratkeremozcan.playwrightutils.schema.ValidateSchemaOptions.at;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(SchemaValidatorExtension.class)
class SchemaValidatorExtensionTest {

  private static final String SPEC = "src/test/resources/schema/openapi.yml";

  private final SchemaValidator ofConstructor;

  SchemaValidatorExtensionTest(SchemaValidator validator) {
    ofConstructor = validator;
  }

  @BeforeAll
  static void injectsIntoLifecycleMethods(SchemaValidator validator) {
    assertThat(validator).isNotNull();
  }

  @Test
  void injectsStandaloneValidator(SchemaValidator validator) {
    var deleted = at("/movies/{id}", "DELETE", 200).strict();

    assertThat(ofConstructor).isNotNull();
    assertThat(
            validator
                .validateSchema(SPEC, Map.of("status", 200, "message", "gone"), deleted)
                .success())
        .isTrue();
    assertThatThrownBy(() -> validator.validateSchema(SPEC, Map.of("status", 200), deleted))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("/message");
  }
}

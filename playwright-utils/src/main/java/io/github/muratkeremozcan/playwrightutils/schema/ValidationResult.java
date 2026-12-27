package io.github.muratkeremozcan.playwrightutils.schema;

import java.util.List;

/** The outcome of one validation. */
public final class ValidationResult {

  private final List<ValidationErrorDetail> errors;

  ValidationResult(List<ValidationErrorDetail> errors) {
    this.errors = List.copyOf(errors);
  }

  /** Returns true when the body follows the schema and the shape. */
  public boolean success() {
    return errors.isEmpty();
  }

  /** Returns every broken rule, or an empty list when the validation passed. */
  public List<ValidationErrorDetail> errors() {
    return errors;
  }

  /** Describes the outcome, with one line for each broken rule. */
  @Override
  public String toString() {
    return ResultText.describe(errors);
  }
}

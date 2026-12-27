package io.github.muratkeremozcan.playwrightutils.webhook;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Lets the tests of a class take a {@link WebhookRegistry} as a parameter. Put it on the class or
 * on an annotation of your own. Nested classes use the one of their outer class.
 */
@Documented
@Inherited
@Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
@ExtendWith(WebhookExtension.class)
public @interface WebhookTest {

  /** Creates the provider of each test. */
  Class<? extends WebhookProviderFactory> provider();

  /**
   * What is deleted after each test. The default also erases the webhooks of tests that run at the
   * same time; choose {@link CleanupStrategy#MATCHED_ONLY} for parallel tests.
   */
  CleanupStrategy cleanup() default CleanupStrategy.FULL_RESET;

  /** How long a wait lasts when its template sets no timeout. */
  long timeoutMillis() default 30_000;

  /** The pause between checks when the template sets none. */
  long intervalMillis() default 1_000;
}

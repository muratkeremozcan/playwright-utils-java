package io.github.muratkeremozcan.playwrightutils.auth;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Turns auth off with {@code @AuthSessionEnabled(false)}: every {@link AuthToken} parameter then
 * receives an empty string, and nobody logs in. A method wins over its class, and a nested class
 * over its enclosing class, so a method can turn auth back on. It also works on an annotation of
 * your own.
 */
@Documented
@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface AuthSessionEnabled {

  /** Whether tokens are obtained. */
  boolean value() default true;
}

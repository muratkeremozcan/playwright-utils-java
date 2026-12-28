package io.github.muratkeremozcan.playwrightutils.auth;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Names the user of every {@link AuthToken} parameter that names none itself. A method wins over
 * its class, and a nested class over its enclosing class. It also works on an annotation of your
 * own.
 */
@Documented
@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface AuthUser {

  /** The user, such as {@code admin}. */
  String value();
}

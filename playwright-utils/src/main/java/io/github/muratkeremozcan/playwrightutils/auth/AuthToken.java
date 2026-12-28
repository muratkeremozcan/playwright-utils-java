package io.github.muratkeremozcan.playwrightutils.auth;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a {@code String} parameter that receives a token from {@link AuthSessionExtension}. It also
 * works on an annotation of your own, such as {@code @AdminToken}.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.PARAMETER, ElementType.ANNOTATION_TYPE})
public @interface AuthToken {

  /**
   * The user whose token to inject. When left out, {@link AuthUser} on the method or class decides,
   * and then the provider's default.
   */
  String value() default "";
}

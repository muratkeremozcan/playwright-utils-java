package io.github.muratkeremozcan.playwrightutils.auth;

import com.microsoft.playwright.APIRequestContext;
import java.util.Optional;

/**
 * What a provider gets when it must log in.
 *
 * @param environment the resolved environment
 * @param user the resolved user
 * @param apiRequest the caller's request context, or empty when the caller passed none
 */
public record LoginContext(
    String environment, String user, Optional<APIRequestContext> apiRequest) {}

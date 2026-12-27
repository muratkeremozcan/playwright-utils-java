package io.github.muratkeremozcan.playwrightutils.webhook;

/** Reports a webhook that passed every matcher and has a body that does not fit the type. */
public final class WebhookPayloadException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  WebhookPayloadException(String message, Throwable cause) {
    super(message, cause);
  }
}

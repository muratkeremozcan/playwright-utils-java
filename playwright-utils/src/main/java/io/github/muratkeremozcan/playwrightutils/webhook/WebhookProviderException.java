package io.github.muratkeremozcan.playwrightutils.webhook;

/** Reports a mock server whose answer a {@link WebhookProvider} cannot use. */
public final class WebhookProviderException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** Creates the exception. */
  public WebhookProviderException(String message) {
    super(message);
  }

  /** Creates the exception with the failure behind it. */
  public WebhookProviderException(String message, Throwable cause) {
    super(message, cause);
  }
}

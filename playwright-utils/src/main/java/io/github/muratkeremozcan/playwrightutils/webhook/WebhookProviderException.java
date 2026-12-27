package io.github.muratkeremozcan.playwrightutils.webhook;

/** Reports a mock server whose answer a {@link WebhookProvider} cannot use. */
public final class WebhookProviderException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** Creates the exception. */
  public WebhookProviderException(String message) {
    super(message);
  }
}

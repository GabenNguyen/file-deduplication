package local.dedupe.error;

/** Bad command line input. */
public final class UsageException extends DedupeException {
  public UsageException(String message) {
    super(message);
  }

  public UsageException(String message, Throwable cause) {
    super(message, cause);
  }
}

package local.dedupe.error;

/** Base type for expected tool failures. */
public class DedupeException extends RuntimeException {
  public DedupeException(String message) {
    super(message);
  }

  public DedupeException(String message, Throwable cause) {
    super(message, cause);
  }
}

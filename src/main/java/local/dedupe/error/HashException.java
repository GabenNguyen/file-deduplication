package local.dedupe.error;

/** Hashing failed. */
public class HashException extends DedupeException {
  public HashException(String message, Throwable cause) {
    super(message, cause);
  }
}

package local.dedupe.error;

/** Folder could not be read. */
public final class ScanException extends DedupeException {
  public ScanException(String message, Throwable cause) {
    super(message, cause);
  }
}

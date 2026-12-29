package local.dedupe.error;

/** Moving files or undoing a move failed. */
public final class MoveFailedException extends DedupeException {
  public MoveFailedException(String message) {
    super(message);
  }

  public MoveFailedException(String message, Throwable cause) {
    super(message, cause);
  }
}

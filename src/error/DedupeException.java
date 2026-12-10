// Custom exception
class DedupeException extends RuntimeException {
  DedupeException(String message) {
    super(message);
  }

  DedupeException(String message, Throwable cause) {
    super(message, cause);
  }
}

// bad usage from the user
final class UsageException extends DedupeException {
  UsageException(String message) {
    super(message);
  }

  UsageException(String message, Throwable cause) {
    super(message, cause);
  }
}

// folder could not be read
final class ScanException extends DedupeException {
  ScanException(String message, Throwable cause) {
    super(message, cause);
  }
}

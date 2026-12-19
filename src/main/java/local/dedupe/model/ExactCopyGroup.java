package local.dedupe.model;

import java.nio.file.Path;
import java.util.List;

/** Files with the same full SHA-256 code. */
public record ExactCopyGroup(String fullHash, long fileSizeBytes, List<Path> filePaths) {
  public ExactCopyGroup {
    filePaths = List.copyOf(filePaths);
  }
}

package local.dedupe.plan;

import java.util.Objects;
import java.nio.file.Path;

/**
 * One move we plan to make.
 * It records where a file is, where it would go, and why.
 * Nothing moves yet.
 */
public record PlannedMove(Path sourcePath, Path destinationPath, String explanation) {

  public PlannedMove {
    Objects.requireNonNull(sourcePath, "sourcePath cannot be null");
    Objects.requireNonNull(destinationPath, "destinationPath cannot be null");
    Objects.requireNonNull(explanation, "explanation cannot be null");
  }
}

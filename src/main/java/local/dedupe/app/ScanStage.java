package local.dedupe.app;

import java.util.Objects;

import local.dedupe.cli.ArgumentsParser;
import local.dedupe.scan.DuplicateDetector;
import local.dedupe.scan.FileScanner;

/**
 * The helpers that read input and find duplicates.
 */
public record ScanStage(
    ArgumentsParser argumentReader,
    FileScanner directoryWalker,
    DuplicateDetector duplicateFinder) {

  /**
   * Checks all three helpers are present.
   * How: reject null values when the object is made.
   * Why: a missing helper would fail much later and be harder to trace.
   */
  public ScanStage {
    Objects.requireNonNull(argumentReader, "argumentReader must not be null");
    Objects.requireNonNull(directoryWalker, "directoryWalker must not be null");
    Objects.requireNonNull(duplicateFinder, "duplicateFinder must not be null");
  }
}

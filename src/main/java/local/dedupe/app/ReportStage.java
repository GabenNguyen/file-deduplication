package local.dedupe.app;

import java.io.PrintStream;
import java.util.Objects;

import local.dedupe.report.PlanReporter;
import local.dedupe.report.ScanReporter;

/**
 * The two report helpers and where they print.
 */
public record ReportStage(
    ScanReporter duplicateReporter,
    PlanReporter moveReporter,
    PrintStream destination) {

  /**
   * Checks the reporters and output stream are present.
   * How: reject null values at construction time.
   * Why: reports must never silently print to nowhere.
   */
  public ReportStage {
    Objects.requireNonNull(duplicateReporter, "duplicateReporter must not be null");
    Objects.requireNonNull(moveReporter, "moveReporter must not be null");
    Objects.requireNonNull(destination, "destination must not be null");
  }
}

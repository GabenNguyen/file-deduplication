package local.dedupe.app;

import java.util.Objects;

import local.dedupe.plan.MovePlanner;

/**
 * All helpers the app needs, grouped into three parts.
 */
public record DedupeServices(
    ScanStage scanStage,
    ReportStage reportStage,
    MovePlanner movePlanner) {

  /**
   * Checks every stage is present.
   * How: reject null values once, at the start.
   * Why: keeps the app from failing halfway through a run.
   */
  public DedupeServices {
    Objects.requireNonNull(scanStage, "scanStage must not be null");
    Objects.requireNonNull(reportStage, "reportStage must not be null");
    Objects.requireNonNull(movePlanner, "movePlanner must not be null");
  }
}

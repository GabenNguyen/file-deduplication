package local.dedupe.app;

import java.util.Objects;

import local.dedupe.cli.CliArguments;
import local.dedupe.cli.CliParser;
import local.dedupe.cli.RunMode;
import local.dedupe.error.DedupeException;
import local.dedupe.hash.Sha256FileHasher;
import local.dedupe.model.DuplicateScanResult;
import local.dedupe.model.FileIndex;
import local.dedupe.plan.FileMover;
import local.dedupe.plan.MovePlan;
import local.dedupe.plan.MovePlanner;
import local.dedupe.report.DuplicateScanReporter;
import local.dedupe.report.MovePlanReporter;
import local.dedupe.scan.DefaultFileFilter;
import local.dedupe.scan.DuplicateDetector;
import local.dedupe.scan.NioFileScanner;

/**
 * The front door of the tool.
 * It connects the helpers and runs them in order.
 */
public class Dedupe {

  private final DedupeServices services;

  /**
   * Keeps all app helpers in one object.
   * How: store the grouped services and reject null.
   * Why: avoids a long constructor.
   */
  public Dedupe(DedupeServices services) {
    this.services = Objects.requireNonNull(services, "services must not be null");
  }

  /**
   * Starts the tool.
   * How: build the helpers, then run the app.
   * Why: keeps wiring in one place so the flow stays easy to read.
   */
  public static void main(String[] args) {
    try {
      ScanStage scanStage = new ScanStage(
          new CliParser(),
          new NioFileScanner(new DefaultFileFilter()),
          new DuplicateDetector(new Sha256FileHasher()));

      ReportStage reportStage = new ReportStage(
          new DuplicateScanReporter(),
          new MovePlanReporter(),
          System.out);

      DedupeServices services = new DedupeServices(
          scanStage,
          reportStage,
          new MovePlanner(),
          new FileMover());

      new Dedupe(services).run(args);
    } catch (DedupeException error) {
      System.err.println("error: " + error.getMessage());
      System.exit(2);
    }
  }

  /**
   * Runs the whole flow.
   * How: read the choices, then either undo or scan, report, plan and move.
   * Why: one clear order makes the app easy to check after a year away.
   */
  void run(String[] args) {
    ScanStage scan = services.scanStage();
    ReportStage report = services.reportStage();

    CliArguments choices = scan.argumentReader().parse(args);

    if (choices.runMode() == RunMode.UNDO) {
      int filesRestored = services.fileMover().undoMoves(choices.rootDir());
      report.destination().println(filesRestored == 0
          ? "Nothing to undo."
          : "Restored " + filesRestored + " file(s).");
      return;
    }

    FileIndex scannedFiles = scan.directoryWalker().scan(choices);
    DuplicateScanResult duplicates = scan.duplicateFinder().findDuplicates(choices, scannedFiles);

    report.duplicateReporter().writeReport(report.destination(), choices, duplicates);

    MovePlan movePlan = services.movePlanner()
        .createMovePlan(choices, scannedFiles, duplicates);
    report.moveReporter().writePlan(report.destination(), choices, movePlan);

    if (choices.runMode() == RunMode.APPLY) {
      int filesMoved = services.fileMover().moveFiles(movePlan, choices.rootDir());
      report.destination().println("Moved " + filesMoved + " file(s). Run --undo to restore.");
    }
  }
}

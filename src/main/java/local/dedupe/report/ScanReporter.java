package local.dedupe.report;

import java.io.PrintStream;

import local.dedupe.cli.CliArguments;
import local.dedupe.model.DuplicateScanResult;

/**
 * Shows the result of a duplicate scan.
 */
@FunctionalInterface
public interface ScanReporter {
  // Put the duplicate result into words the person can read.
  void writeReport(PrintStream output, CliArguments args, DuplicateScanResult scanResult);
}

package local.dedupe.app;

import java.io.PrintStream;
import java.util.Objects;

import local.dedupe.cli.ArgumentsParser;
import local.dedupe.cli.CliArguments;
import local.dedupe.cli.CliParser;
import local.dedupe.error.DedupeException;
import local.dedupe.hash.Sha256FileHasher;
import local.dedupe.model.DuplicateScanResult;
import local.dedupe.model.FileIndex;
import local.dedupe.report.DuplicateScanReporter;
import local.dedupe.report.ScanReporter;
import local.dedupe.scan.DefaultFileFilter;
import local.dedupe.scan.DuplicateDetector;
import local.dedupe.scan.FileScanner;
import local.dedupe.scan.NioFileScanner;

public class Dedupe {
  private final ArgumentsParser argumentParser;
  private final FileScanner directoryScanner;
  private final DuplicateDetector duplicateDetector;
  private final ScanReporter scanReporter;
  private final PrintStream output;

  public Dedupe(ArgumentsParser argumentParser, FileScanner directoryScanner,
      DuplicateDetector duplicateDetector, ScanReporter scanReporter, PrintStream output) {
    this.argumentParser = Objects.requireNonNull(argumentParser, "argumentParser must not be null");
    this.directoryScanner = Objects.requireNonNull(directoryScanner, "directoryScanner must not be null");
    this.duplicateDetector = Objects.requireNonNull(duplicateDetector, "duplicateDetector must not be null");
    this.scanReporter = Objects.requireNonNull(scanReporter, "scanReporter must not be null");
    this.output = Objects.requireNonNull(output, "output must not be null");
  }

  public static void main(String[] args) {
    try {
      new Dedupe(
          new CliParser(),
          new NioFileScanner(new DefaultFileFilter()),
          new DuplicateDetector(new Sha256FileHasher()),
          new DuplicateScanReporter(),
          System.out
      ).run(args);
    } catch (DedupeException e) {
      System.err.println("error: " + e.getMessage());
      System.exit(2);
    }
  }

  void run(String[] args) {
    CliArguments arguments = argumentParser.parse(args); // Read what the person typed.
    FileIndex fileIndex = directoryScanner.scan(arguments); // Walk the folder.
    DuplicateScanResult result = duplicateDetector.findDuplicates(arguments, fileIndex); // Find copies.
    scanReporter.writeReport(output, arguments, result); // Show the result.
  }
}

package local.dedupe.report;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;

import local.dedupe.cli.CliArguments;
import local.dedupe.model.DuplicateScanResult;
import local.dedupe.model.ExactCopyGroup;
import local.dedupe.model.ReviewCandidateGroup;

/**
 * Prints the duplicate result in plain English.
 */
public class DuplicateScanReporter implements ScanReporter {

  // Show the title, then the two kinds of result.
  @Override
  public void writeReport(PrintStream output, CliArguments args, DuplicateScanResult scanResult) {
    printTitle(output, args);
    output.println();

    printExactCopies(output, args, scanResult.exactCopies());
    output.println();

    printReviewCandidates(output, args, scanResult.candidateGroups());
    output.println();

    output.println("End of report. No files were moved.");
  }

  // Tell the person this was only a preview and where we looked.
  private void printTitle(PrintStream output, CliArguments args) {
    output.println("==================================================");
    output.println("  DUPLICATE CHECK - PREVIEW ONLY");
    output.println("==================================================");
    output.println();
    output.println("Folder :  " + args.rootDir());
    output.println("Mode   :  " + args.runMode().getLabel() + "  (nothing is moved)");
  }

  // Show files that are the same from beginning to end.
  private void printExactCopies(PrintStream output, CliArguments args, List<ExactCopyGroup> exactCopies) {
    output.println("EXACT COPIES");
    output.println("------------");
    output.println("These files are the same all the way through.");

    if (exactCopies.isEmpty()) {
      output.println("None found.");
      return;
    }

    for (ExactCopyGroup group : exactCopies) {
      printGroup(output, args, group.fileSizeBytes(), group.filePaths());
    }
  }

  // Show files that only look alike. We do not move these.
  private void printReviewCandidates(PrintStream output, CliArguments args,
      List<ReviewCandidateGroup> reviewGroups) {
    output.println("NEAR CANDIDATES - REVIEW ONLY");
    output.println("-----------------------------");
    output.println("These files look alike, but we cannot prove they are the same.");

    if (reviewGroups.isEmpty()) {
      output.println("None found.");
      return;
    }

    for (ReviewCandidateGroup group : reviewGroups) {
      printGroup(output, args, group.fileSizeBytes(), group.filePaths());
    }
  }

  // Print one pile of files and where to find them.
  private void printGroup(PrintStream output, CliArguments args, long fileSizeBytes, List<Path> filePaths) {
    output.println();
    output.printf("  %s  x  %d files%n", formatSize(fileSizeBytes), filePaths.size());

    for (Path path : filePaths) {
      output.println("     " + args.rootDir().relativize(path));
    }
  }

  // Turn a byte count into text that is easy to read.
  private String formatSize(long bytes) {
    if (bytes < 1024) return bytes + " B";
    if (bytes < 1024L * 1024) return String.format("%.1f KB", bytes / 1024.0);
    if (bytes < 1024L * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024));
    return String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024));
  }
}

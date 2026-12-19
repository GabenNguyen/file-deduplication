package local.dedupe.report;

import java.io.PrintStream;
import java.util.List;
import java.util.Map;

import local.dedupe.cli.CliArguments;
import local.dedupe.model.FileEntry;
import local.dedupe.model.FileIndex;
import local.dedupe.model.ScanSummary;

public class DryRunReport implements Report {
  @Override
  public void writeTo(PrintStream output, CliArguments arguments, FileIndex fileIndex) {
    ScanSummary summary = fileIndex.summariseScanResult();
    List<Map.Entry<Long, List<FileEntry>>> groups = fileIndex.getCandidateGroups();

    output.println("==================================================");
    output.println("  DUPLICATE CHECK - PREVIEW ONLY");
    output.println("==================================================");
    output.println();
    output.println("Folder :  " + arguments.rootDir());
    output.println("Mode   :  " + arguments.runMode().getLabel() + "  (nothing is moved)");
    output.println();
    output.println("WHAT WE FOUND");
    output.println("-------------");
    output.printf("  Files found        :  %s%n", number(summary.scannedFileCount()));
    output.printf("  Files skipped      :  %s%n", number(summary.skippedFileCount()));
    output.printf("  Files to compare   :  %s%n", number(summary.collectedFileCount()));
    output.printf("  Same-size groups   :  %s%n", number(groups.size()));
    output.printf("  Files in groups    :  %s%n", number(summary.candidateGroupCount()));
    output.println();
    output.println("These are only possible matches. Same size does not mean same file.");
    output.println();

    if (groups.isEmpty()) {
      output.println("No files share a size, so there are no possible matches.");
      output.println();
      return;
    }

    output.println("POSSIBLE MATCHES");
    output.println("----------------");
    for (Map.Entry<Long, List<FileEntry>> group : groups) {
      output.printf("%n  %s  x  %s files%n", readableSize(group.getKey()), number(group.getValue().size()));
      for (FileEntry entry : group.getValue()) {
        output.println("     " + entry.relativePath());
      }
    }
    output.println();
    output.println("End of report. No files were moved.");
  }

  private String number(int value) {
    return String.format("%,d", value);
  }

  private String readableSize(long bytes) {
    if (bytes < 1024) return bytes + " B";
    if (bytes < 1024L * 1024) return String.format("%.1f KB", bytes / 1024.0);
    if (bytes < 1024L * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024));
    return String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024));
  }
}

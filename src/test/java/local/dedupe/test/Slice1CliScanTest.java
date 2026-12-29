package local.dedupe.test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

import local.dedupe.cli.CliArguments;
import local.dedupe.cli.CliParser;
import local.dedupe.cli.RunMode;
import local.dedupe.error.UsageException;
import local.dedupe.model.FileEntry;
import local.dedupe.model.FileIndex;
import local.dedupe.model.ScanSummary;
import local.dedupe.report.DryRunReport;
import local.dedupe.scan.DefaultFileFilter;
import local.dedupe.scan.NioFileScanner;

public final class Slice1CliScanTest {

  public static void main(String[] args) throws Exception {
    Path root = Files.createTempDirectory("dedupe-slice1-");
    try {
      check("CLI flags parse into choices", testCliParser(root));
      check("bad CLI input is rejected", testBadCliInput(root));
      check("scanner filters hidden, symlink and managed folders", testScanAndIndex(root));
      check("dry-run report prints the preview", testDryRunReport(root));
    } finally {
      deleteFolder(root);
    }
  }

  private static boolean testCliParser(Path root) {
    CliParser parser = new CliParser();

    CliArguments choices = parser.parse(new String[] {
        "--dir", root.toString(), "--min-size", "2KB" });
    if (!choices.rootDir().equals(root.toAbsolutePath().normalize())
        || choices.minFileSize() != 2048
        || choices.runMode() != RunMode.DRY_RUN) {
      return false;
    }

    CliArguments megabytes = parser.parse(new String[] { "--min-size", "3MB" });
    CliArguments applying = parser.parse(new String[] { "--dir", root.toString(), "--apply" });
    CliArguments undoing = parser.parse(new String[] { "--dir", root.toString(), "--undo" });

    return megabytes.minFileSize() == 3L * 1024 * 1024
        && applying.runMode() == RunMode.APPLY
        && undoing.runMode() == RunMode.UNDO;
  }

  private static boolean testBadCliInput(Path root) {
    CliParser parser = new CliParser();
    String[][] badInputs = {
        { "--unknown" },
        { "--min-size" },
        { "--min-size", "-1" },
        { "--dir", root.resolve("does-not-exist").toString() }
    };

    for (String[] badInput : badInputs) {
      try {
        parser.parse(badInput);
        return false;
      } catch (UsageException expected) {
        // expected for every bad input
      }
    }
    return true;
  }

  private static boolean testScanAndIndex(Path root) throws Exception {
    Files.writeString(root.resolve("photo.jpg"), "0123456789", StandardCharsets.UTF_8);
    Files.writeString(root.resolve("copy.jpg"), "abcdefghij", StandardCharsets.UTF_8);
    Files.writeString(root.resolve("notes.txt"), "abc", StandardCharsets.UTF_8);
    Files.writeString(root.resolve(".secret"), "12345", StandardCharsets.UTF_8);
    Files.createSymbolicLink(root.resolve("shortcut.jpg"), root.resolve("photo.jpg"));
    Files.createDirectories(root.resolve("quarantine"));
    Files.writeString(root.resolve("quarantine/old.txt"), "0123456789", StandardCharsets.UTF_8);
    Files.createDirectories(root.resolve("type/Images/date/2026-01"));
    Files.writeString(root.resolve("type/Images/date/2026-01/x.jpg"), "0123456789",
        StandardCharsets.UTF_8);
    Files.createDirectories(root.resolve("sub"));
    Files.writeString(root.resolve("sub/video.mp4"), "01234567890123456789", StandardCharsets.UTF_8);

    CliArguments choices = new CliParser()
        .parse(new String[] { "--dir", root.toString(), "--min-size", "5" });
    FileIndex index = new NioFileScanner(new DefaultFileFilter()).scan(choices);

    List<String> collectedNames = index.getScannedFiles().stream()
        .map(entry -> entry.relativePath().toString())
        .sorted()
        .toList();
    if (!collectedNames.equals(List.of("copy.jpg", "photo.jpg", "sub/video.mp4"))) {
      return false;
    }
    if (index.getCandidateGroups().size() != 1
        || index.getCandidateGroups().get(0).getKey() != 10L
        || index.getCandidateGroups().get(0).getValue().size() != 2) {
      return false;
    }

    ScanSummary summary = index.summariseScanResult();
    return summary.collectedFileCount() == 3 && summary.candidateGroupCount() == 2;
  }

  private static boolean testDryRunReport(Path root) throws Exception {
    CliArguments choices = new CliArguments(root, 0, RunMode.DRY_RUN);
    FileIndex index = new FileIndex(List.of(
        new FileEntry(Path.of("a.txt"), 5, 0),
        new FileEntry(Path.of("b.txt"), 5, 0)), 2, 0);

    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    new DryRunReport().writeTo(new PrintStream(buffer, true, StandardCharsets.UTF_8), choices, index);
    String report = buffer.toString(StandardCharsets.UTF_8);

    return report.contains("DUPLICATE CHECK - PREVIEW ONLY")
        && report.contains("a.txt")
        && report.contains("No files were moved.");
  }

  private static void check(String label, boolean passed) {
    if (!passed) {
      throw new AssertionError("failed: " + label);
    }
    System.out.println("ok: " + label);
  }

  private static void deleteFolder(Path root) throws Exception {
    try (var paths = Files.walk(root)) {
      paths.sorted(Comparator.reverseOrder()).forEach(path -> {
        try {
          Files.deleteIfExists(path);
        } catch (Exception ignored) {
          // best-effort cleanup of the temporary folder
        }
      });
    }
  }
}

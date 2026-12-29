package local.dedupe.test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import local.dedupe.cli.CliArguments;
import local.dedupe.cli.RunMode;
import local.dedupe.model.DuplicateScanResult;
import local.dedupe.model.ExactCopyGroup;
import local.dedupe.model.FileEntry;
import local.dedupe.model.FileIndex;
import local.dedupe.plan.MovePlan;
import local.dedupe.plan.MovePlanner;
import local.dedupe.plan.PlannedMove;
import local.dedupe.report.DuplicateScanReporter;
import local.dedupe.report.MovePlanReporter;

public final class Slice3MovePlanningTest {

  public static void main(String[] args) throws Exception {
    Path root = Files.createTempDirectory("dedupe-slice3-");
    try {
      check("planner keeps oldest, quarantines copies and sorts by type", testMovePlanner(root));
      check("planner avoids name collisions", testCollisions(root));
      check("reporters print readable results", testReporters(root));
    } finally {
      deleteFolder(root);
    }
  }

  private static boolean testMovePlanner(Path root) throws Exception {
    Path older = root.resolve("old/one.txt");
    Path newer = root.resolve("new/two.txt");
    Path photo = root.resolve("photo.jpg");
    Files.createDirectories(older.getParent());
    Files.createDirectories(newer.getParent());
    Files.writeString(older, "same", StandardCharsets.UTF_8);
    Files.writeString(newer, "same", StandardCharsets.UTF_8);
    Files.writeString(photo, "image", StandardCharsets.UTF_8);
    Files.setLastModifiedTime(older, FileTime.fromMillis(1_700_000_000_000L));
    Files.setLastModifiedTime(newer, FileTime.fromMillis(1_800_000_000_000L));

    CliArguments choices = new CliArguments(root, 0, RunMode.DRY_RUN);
    FileIndex index = new FileIndex(List.of(
        entry(root, older), entry(root, newer), entry(root, photo)), 3, 0);
    DuplicateScanResult duplicates = new DuplicateScanResult(
        List.of(new ExactCopyGroup("hash", 4, List.of(older, newer))), List.of());

    MovePlan plan = new MovePlanner().createMovePlan(choices, index, duplicates);
    Map<Path, PlannedMove> movesBySource = new HashMap<>();
    for (PlannedMove move : plan.plannedMoves()) {
      movesBySource.put(move.sourcePath(), move);
    }

    PlannedMove kept = movesBySource.get(older);
    PlannedMove quarantined = movesBySource.get(newer);
    PlannedMove sorted = movesBySource.get(photo);

    return plan.plannedMoves().size() == 3
        && kept != null
        && kept.destinationPath().startsWith(root.resolve("type/Documents/date/"))
        && kept.destinationPath().getFileName().toString().equals("one.txt")
        && kept.explanation().equals("Kept as the original")
        && quarantined != null
        && quarantined.destinationPath().equals(root.resolve("quarantine/two.txt"))
        && quarantined.explanation().equals("Exact copy - held in quarantine")
        && sorted != null
        && sorted.destinationPath().startsWith(root.resolve("type/Images/date/"))
        && sorted.destinationPath().getFileName().toString().equals("photo.jpg")
        && sorted.explanation().equals("Sorted by type and date");
  }

  private static boolean testCollisions(Path root) throws Exception {
    Path first = root.resolve("a/photo.jpg");
    Path second = root.resolve("b/photo.jpg");
    Files.createDirectories(first.getParent());
    Files.createDirectories(second.getParent());
    Files.writeString(first, "first", StandardCharsets.UTF_8);
    Files.writeString(second, "second photo", StandardCharsets.UTF_8);
    Files.setLastModifiedTime(first, FileTime.fromMillis(1_700_000_000_000L));
    Files.setLastModifiedTime(second, FileTime.fromMillis(1_700_000_000_000L));

    CliArguments choices = new CliArguments(root, 0, RunMode.DRY_RUN);
    FileIndex index = new FileIndex(List.of(entry(root, first), entry(root, second)), 2, 0);
    DuplicateScanResult noDuplicates = new DuplicateScanResult(List.of(), List.of());

    MovePlan plan = new MovePlanner().createMovePlan(choices, index, noDuplicates);
    return plan.plannedMoves().size() == 2
        && plan.plannedMoves().get(0).destinationPath().getFileName().toString().equals("photo.jpg")
        && plan.plannedMoves().get(1).destinationPath().getFileName().toString().equals("photo_1.jpg");
  }

  private static boolean testReporters(Path root) {
    CliArguments choices = new CliArguments(root, 0, RunMode.DRY_RUN);
    Path oldFile = root.resolve("old/one.txt");
    Path copyFile = root.resolve("quarantine/two.txt");

    DuplicateScanResult duplicates = new DuplicateScanResult(
        List.of(new ExactCopyGroup("hash", 4, List.of(oldFile, copyFile))),
        List.of(new local.dedupe.model.ReviewCandidateGroup(
            "edge", 4, List.of(oldFile, root.resolve("another.txt")))));

    ByteArrayOutputStream scanOutput = new ByteArrayOutputStream();
    new DuplicateScanReporter()
        .writeReport(new PrintStream(scanOutput, true, StandardCharsets.UTF_8), choices, duplicates);
    String scanText = scanOutput.toString(StandardCharsets.UTF_8);

    MovePlan plan = new MovePlan(List.of(new PlannedMove(oldFile, copyFile, "Exact copy")));
    ByteArrayOutputStream planOutput = new ByteArrayOutputStream();
    new MovePlanReporter()
        .writePlan(new PrintStream(planOutput, true, StandardCharsets.UTF_8), choices, plan);
    String planText = planOutput.toString(StandardCharsets.UTF_8);

    return scanText.contains("EXACT COPIES")
        && scanText.contains("NEAR CANDIDATES - REVIEW ONLY")
        && scanText.contains("End of report.")
        && planText.contains("MOVE PLAN")
        && planText.contains("from: old/one.txt")
        && planText.contains("to: quarantine/two.txt")
        && planText.contains("End of plan.");
  }

  private static FileEntry entry(Path root, Path file) throws Exception {
    return new FileEntry(
        root.relativize(file),
        Files.size(file),
        Files.getLastModifiedTime(file).toMillis());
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

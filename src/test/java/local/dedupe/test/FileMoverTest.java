package local.dedupe.test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

import local.dedupe.cli.CliArguments;
import local.dedupe.cli.RunMode;
import local.dedupe.error.MoveFailedException;
import local.dedupe.model.FileIndex;
import local.dedupe.plan.FileMover;
import local.dedupe.plan.MovePlan;
import local.dedupe.plan.PlannedMove;
import local.dedupe.scan.DefaultFileFilter;
import local.dedupe.scan.NioFileScanner;

public final class FileMoverTest {

  public static void main(String[] args) throws Exception {
    Path root = Files.createTempDirectory("dedupe-slice4-");
    try {
      check("moves files and skips managed folders on re-scan", testMoveFiles(root));
      check("undo restores original files", testUndoMoves(root));
      check("move refuses while undo log exists", testRefusesExistingUndoLog(root));
    } finally {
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

  private static boolean testMoveFiles(Path root) throws Exception {
    Path a = root.resolve("a.txt");
    Path b = root.resolve("b.txt");
    Files.writeString(a, "same", StandardCharsets.UTF_8);
    Files.writeString(b, "same", StandardCharsets.UTF_8);

    Path keeper = root.resolve("type/Documents/date/2026-01/a.txt");
    Path duplicate = root.resolve("quarantine/b.txt");
    MovePlan plan = new MovePlan(List.of(
        new PlannedMove(a, keeper, "Kept as the original"),
        new PlannedMove(b, duplicate, "Exact copy - held in quarantine")));

    int movesDone = new FileMover().moveFiles(plan, root);
    if (movesDone != 2 || Files.exists(a) || Files.exists(b)
        || !Files.readString(keeper).equals("same")
        || !Files.readString(duplicate).equals("same")
        || !Files.exists(root.resolve(".dedupe-undo"))) {
      return false;
    }

    CliArguments choices = new CliArguments(root, 0, RunMode.DRY_RUN);
    FileIndex index = new NioFileScanner(new DefaultFileFilter()).scan(choices);
    return index.getScannedFiles().isEmpty();
  }

  private static boolean testUndoMoves(Path root) throws Exception {
    int movesUndone = new FileMover().undoMoves(root);
    return movesUndone == 2
        && Files.readString(root.resolve("a.txt")).equals("same")
        && Files.readString(root.resolve("b.txt")).equals("same")
        && !Files.exists(root.resolve("type/Documents/date/2026-01/a.txt"))
        && !Files.exists(root.resolve("quarantine/b.txt"))
        && !Files.exists(root.resolve(".dedupe-undo"));
  }

  private static boolean testRefusesExistingUndoLog(Path root) throws Exception {
    Path a = root.resolve("a.txt");
    Files.writeString(a, "same", StandardCharsets.UTF_8);
    Path keeper = root.resolve("type/Documents/date/2026-01/a.txt");
    MovePlan plan = new MovePlan(List.of(new PlannedMove(a, keeper, "Kept as the original")));
    FileMover mover = new FileMover();

    mover.moveFiles(plan, root);
    try {
      mover.moveFiles(plan, root);
      return false;
    } catch (MoveFailedException expected) {
      return Files.exists(keeper)
          && !Files.exists(a)
          && Files.exists(root.resolve(".dedupe-undo"));
    }
  }

  private static void check(String label, boolean passed) {
    if (!passed) {
      throw new AssertionError("failed: " + label);
    }
    System.out.println("ok: " + label);
  }
}

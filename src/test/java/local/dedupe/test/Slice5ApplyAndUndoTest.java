package local.dedupe.test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

import local.dedupe.app.Dedupe;
import local.dedupe.cli.CliArguments;
import local.dedupe.cli.CliParser;
import local.dedupe.cli.RunMode;
import local.dedupe.plan.FileMover;
import local.dedupe.plan.MovePlan;
import local.dedupe.plan.PlannedMove;

public final class Slice5ApplyAndUndoTest {

  public static void main(String[] args) throws Exception {
    Path root = Files.createTempDirectory("dedupe-slice5-");
    try {
      check("yes flag skips the confirmation prompt", testYesFlag(root));
      check("answers are understood in plain language", testAnswers());
      check("undo removes only folders created by the move", testUndoCleanup(root));
    } finally {
      deleteFolder(root);
    }
  }

  private static boolean testYesFlag(Path root) {
    CliParser parser = new CliParser();
    CliArguments withYes = parser.parse(new String[] { "--dir", root.toString(), "--apply", "--yes" });
    CliArguments plain = parser.parse(new String[] { "--dir", root.toString(), "--apply" });
    CliArguments shortYes = parser.parse(new String[] { "--dir", root.toString(), "-y" });

    return withYes.skipConfirmation()
        && !plain.skipConfirmation()
        && shortYes.skipConfirmation()
        && withYes.runMode() == RunMode.APPLY;
  }

  private static boolean testAnswers() {
    return Dedupe.approved("y")
        && Dedupe.approved("YES")
        && Dedupe.approved("  yes  ")
        && !Dedupe.approved("n")
        && !Dedupe.approved("")
        && !Dedupe.approved(null);
  }

  private static boolean testUndoCleanup(Path root) throws Exception {
    Path original = root.resolve("notes.txt");
    Path photo = root.resolve("photo.jpg");
    Files.writeString(original, "keep me", StandardCharsets.UTF_8);
    Files.writeString(photo, "image bytes", StandardCharsets.UTF_8);

    Path sorted = root.resolve("type/Documents/date/2026-01/notes.txt");
    Path handMadeDateFolder = root.resolve("type/Documents/date");
    Path handMadeQuarantine = root.resolve("quarantine");
    Path createdImageFolder = root.resolve("type/Images");
    Files.createDirectories(handMadeDateFolder);
    Files.createDirectories(handMadeQuarantine);

    MovePlan plan = new MovePlan(List.of(
        new PlannedMove(original, sorted, "Sorted by type and date"),
        new PlannedMove(photo, createdImageFolder.resolve("date/2026-01/photo.jpg"),
            "Sorted by type and date")));
    FileMover mover = new FileMover();

    mover.moveFiles(plan, root);
    int filesRestored = mover.undoMoves(root);

    return filesRestored == 2
        && Files.readString(original).equals("keep me")
        && Files.readString(photo).equals("image bytes")
        && !Files.exists(sorted)
        && !Files.exists(sorted.getParent())
        && !Files.exists(createdImageFolder)
        && Files.isDirectory(handMadeDateFolder)
        && Files.isDirectory(handMadeQuarantine)
        && !Files.exists(root.resolve(".dedupe-undo"));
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

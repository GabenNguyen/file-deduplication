package local.dedupe.plan;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import local.dedupe.error.MoveFailedException;

/**
 * Moves the planned files and keeps an undo log so --undo can put them back.
 */
public final class FileMover {

  private static final String UNDO_LOG_NAME = ".dedupe-undo";

  /**
   * Moves every file in the plan and writes down each move.
   * How: check the whole plan first, then move one file at a time and note it down.
   * Why: if a move fails partway, --undo can restore the files that already moved.
   */
  public int moveFiles(MovePlan plan, Path rootDir) {
    Path undoLog = rootDir.resolve(UNDO_LOG_NAME);
    if (Files.exists(undoLog)) {
      throw new MoveFailedException("last move has not been undone; run --undo first");
    }

    checkBeforeMoving(plan, rootDir);

    int movesDone = 0;
    try {
      for (PlannedMove move : plan.plannedMoves()) {
        Files.createDirectories(move.destinationPath().getParent());
        Files.move(move.sourcePath(), move.destinationPath());
        saveMoveToLog(undoLog, move);
        movesDone++;
      }
    } catch (IOException error) {
      throw new MoveFailedException(
          "moving stopped after " + movesDone + " file(s); run --undo to restore", error);
    }

    return movesDone;
  }

  /**
   * Puts back the files moved by the last run.
   * How: read the undo log and undo the moves in reverse order.
   * Why: files return to their original folders, then the log is deleted.
   */
  public int undoMoves(Path rootDir) {
    Path undoLog = rootDir.resolve(UNDO_LOG_NAME);
    if (!Files.exists(undoLog)) {
      return 0;
    }

    List<SavedMove> savedMoves = readUndoLog(undoLog);
    checkBeforeUndoing(savedMoves);

    int movesUndone = 0;
    try {
      for (SavedMove savedMove : savedMoves.reversed()) {
        Files.createDirectories(savedMove.originalPath().getParent());
        Files.move(savedMove.newPath(), savedMove.originalPath());
        movesUndone++;
      }
      Files.delete(undoLog);
    } catch (IOException error) {
      writeUndoLog(undoLog, savedMoves.subList(0, savedMoves.size() - movesUndone));
      throw new MoveFailedException(
          "undo stopped after " + movesUndone + " file(s); the rest are still in the log", error);
    }

    return movesUndone;
  }

  /**
   * Checks the whole plan before any file is touched.
   * Why: a bad plan stops with a clear message instead of moving half the files.
   */
  private void checkBeforeMoving(MovePlan plan, Path rootDir) {
    Set<Path> originalPaths = new HashSet<>();
    Set<Path> newPaths = new HashSet<>();

    for (PlannedMove move : plan.plannedMoves()) {
      Path originalPath = move.sourcePath();
      Path newPath = move.destinationPath();

      if (!originalPath.startsWith(rootDir) || !newPath.startsWith(rootDir)) {
        throw new MoveFailedException(
            "move leaves the chosen folder: " + originalPath + " -> " + newPath);
      }
      if (!Files.isRegularFile(originalPath)) {
        throw new MoveFailedException("not a file: " + originalPath);
      }
      if (Files.exists(newPath)) {
        throw new MoveFailedException("already exists: " + newPath);
      }
      if (!originalPaths.add(originalPath)) {
        throw new MoveFailedException("listed twice: " + originalPath);
      }
      if (!newPaths.add(newPath)) {
        throw new MoveFailedException("two files would land on: " + newPath);
      }
    }
  }

  /**
   * Checks that every moved file is still in place and its old spot is free.
   * Why: undo must never overwrite a file you added yourself.
   */
  private void checkBeforeUndoing(List<SavedMove> savedMoves) {
    for (SavedMove savedMove : savedMoves) {
      if (!Files.isRegularFile(savedMove.newPath())) {
        throw new MoveFailedException("cannot undo; moved file is missing: " + savedMove.newPath());
      }
      if (Files.exists(savedMove.originalPath())) {
        throw new MoveFailedException(
            "cannot undo; old spot is taken: " + savedMove.originalPath());
      }
    }
  }

  private void saveMoveToLog(Path undoLog, PlannedMove move) throws IOException {
    String line = encodePaths(move.sourcePath(), move.destinationPath()) + System.lineSeparator();
    Files.writeString(undoLog, line, StandardCharsets.UTF_8,
        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
  }

  private void writeUndoLog(Path undoLog, List<SavedMove> savedMoves) {
    Path temporaryLog = undoLog.resolveSibling(UNDO_LOG_NAME + ".tmp");
    try {
      StringBuilder logText = new StringBuilder();
      for (SavedMove savedMove : savedMoves) {
        logText.append(encodePaths(savedMove.originalPath(), savedMove.newPath()))
            .append(System.lineSeparator());
      }
      Files.writeString(temporaryLog, logText.toString(), StandardCharsets.UTF_8);
      try {
        Files.move(temporaryLog, undoLog,
            StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (AtomicMoveNotSupportedException error) {
        Files.move(temporaryLog, undoLog, StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (IOException error) {
      throw new MoveFailedException("could not update the undo log: " + undoLog, error);
    }
  }

  private List<SavedMove> readUndoLog(Path undoLog) {
    try {
      List<String> lines = Files.readAllLines(undoLog, StandardCharsets.UTF_8);
      List<SavedMove> savedMoves = new ArrayList<>(lines.size());
      for (String line : lines) {
        if (line.isBlank()) {
          continue;
        }
        String[] pathParts = line.split("\t", 2);
        if (pathParts.length != 2) {
          throw new MoveFailedException("undo log is damaged: " + undoLog);
        }
        savedMoves.add(new SavedMove(
            decodePath(pathParts[0], undoLog), decodePath(pathParts[1], undoLog)));
      }
      return savedMoves;
    } catch (IOException error) {
      throw new MoveFailedException("could not read the undo log: " + undoLog, error);
    }
  }

  /**
   * Stores two paths on one line in a safe coded form.
   * Why: coding them keeps spaces and odd characters from breaking the log.
   */
  private String encodePaths(Path originalPath, Path newPath) {
    Base64.Encoder encoder = Base64.getEncoder();
    return encoder.encodeToString(originalPath.toString().getBytes(StandardCharsets.UTF_8))
        + "\t"
        + encoder.encodeToString(newPath.toString().getBytes(StandardCharsets.UTF_8));
  }

  private Path decodePath(String codedPath, Path undoLog) {
    try {
      return Path.of(new String(Base64.getDecoder().decode(codedPath), StandardCharsets.UTF_8));
    } catch (IllegalArgumentException error) {
      throw new MoveFailedException("undo log is damaged: " + undoLog, error);
    }
  }

  private record SavedMove(Path originalPath, Path newPath) {
  }
}

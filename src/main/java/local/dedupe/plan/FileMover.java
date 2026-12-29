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
  private static final String MOVE_MARKER = "M";
  private static final String FOLDER_MARKER = "D";

  private sealed interface UndoStep permits SavedMove, CreatedFolder {
  }

  private record SavedMove(Path originalPath, Path newPath) implements UndoStep {
  }

  private record CreatedFolder(Path folderPath) implements UndoStep {
  }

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
        Path newParent = move.destinationPath().getParent();
        List<Path> newFolders = foldersToCreate(newParent, rootDir);
        Files.createDirectories(newParent);
        saveFoldersToLog(undoLog, newFolders);
        Files.move(move.sourcePath(), move.destinationPath());
        appendStep(undoLog, new SavedMove(move.sourcePath(), move.destinationPath()));
        movesDone++;
      }
    } catch (IOException error) {
      throw new MoveFailedException(
          "moving stopped after " + movesDone + " file(s); run --undo to restore", error);
    }

    return movesDone;
  }

  /**
   * Puts back the files moved by the last run and removes the folders it created.
   * How: replay the undo log backwards and delete it once every step is undone.
   * Why: files return to their original folders without touching folders made by hand.
   */
  public int undoMoves(Path rootDir) {
    Path undoLog = rootDir.resolve(UNDO_LOG_NAME);
    if (!Files.exists(undoLog)) {
      return 0;
    }

    List<UndoStep> steps = readUndoLog(undoLog);
    checkBeforeUndoing(steps);

    int movesUndone = 0;
    int stepsUndone = 0;
    try {
      for (UndoStep step : steps.reversed()) {
        if (step instanceof SavedMove savedMove) {
          Files.createDirectories(savedMove.originalPath().getParent());
          Files.move(savedMove.newPath(), savedMove.originalPath());
          movesUndone++;
        } else if (step instanceof CreatedFolder createdFolder) {
          try {
            Files.delete(createdFolder.folderPath()); // only succeeds when empty
          } catch (IOException ignored) {
            // leave folders that still hold something, including ones made by hand
          }
        }
        stepsUndone++;
      }
      Files.delete(undoLog);
    } catch (IOException error) {
      writeUndoLog(undoLog, steps.subList(0, steps.size() - stepsUndone));
      throw new MoveFailedException(
          "undo stopped after " + movesUndone + " file(s); the rest are still in the log", error);
    }

    return movesUndone;
  }

  /**
   * Finds the folders missing between the root and a destination folder, shallowest first.
   * Why: undo needs to know exactly which folders this run created.
   */
  private List<Path> foldersToCreate(Path newParent, Path rootDir) {
    List<Path> newFolders = new ArrayList<>();
    Path currentFolder = newParent;
    while (currentFolder != null && currentFolder.startsWith(rootDir) && !Files.exists(currentFolder)) {
      newFolders.add(currentFolder);
      currentFolder = currentFolder.getParent();
    }
    return newFolders.reversed();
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
  private void checkBeforeUndoing(List<UndoStep> steps) {
    for (UndoStep step : steps) {
      if (step instanceof SavedMove savedMove) {
        if (!Files.isRegularFile(savedMove.newPath())) {
          throw new MoveFailedException("cannot undo; moved file is missing: " + savedMove.newPath());
        }
        if (Files.exists(savedMove.originalPath())) {
          throw new MoveFailedException(
              "cannot undo; old spot is taken: " + savedMove.originalPath());
        }
      }
    }
  }

  private void saveFoldersToLog(Path undoLog, List<Path> newFolders) throws IOException {
    for (Path folderPath : newFolders) {
      appendStep(undoLog, new CreatedFolder(folderPath));
    }
  }

  private void appendStep(Path undoLog, UndoStep step) throws IOException {
    Files.writeString(undoLog, encode(step) + System.lineSeparator(), StandardCharsets.UTF_8,
        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
  }

  private void writeUndoLog(Path undoLog, List<UndoStep> steps) {
    Path temporaryLog = undoLog.resolveSibling(UNDO_LOG_NAME + ".tmp");
    try {
      StringBuilder logText = new StringBuilder();
      for (UndoStep step : steps) {
        logText.append(encode(step)).append(System.lineSeparator());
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

  private List<UndoStep> readUndoLog(Path undoLog) {
    try {
      List<String> lines = Files.readAllLines(undoLog, StandardCharsets.UTF_8);
      List<UndoStep> steps = new ArrayList<>(lines.size());
      for (String line : lines) {
        if (!line.isBlank()) {
          steps.add(decodeStep(line, undoLog));
        }
      }
      return steps;
    } catch (IOException error) {
      throw new MoveFailedException("could not read the undo log: " + undoLog, error);
    }
  }

  /**
   * Stores one step on a line in a safe coded form.
   * Why: coding the paths keeps spaces and odd characters from breaking the log.
   */
  private String encode(UndoStep step) {
    Base64.Encoder encoder = Base64.getEncoder();
    if (step instanceof SavedMove savedMove) {
      return MOVE_MARKER + "\t"
          + encodePath(encoder, savedMove.originalPath()) + "\t"
          + encodePath(encoder, savedMove.newPath());
    }
    CreatedFolder createdFolder = (CreatedFolder) step;
    return FOLDER_MARKER + "\t" + encodePath(encoder, createdFolder.folderPath());
  }

  private String encodePath(Base64.Encoder encoder, Path path) {
    return encoder.encodeToString(path.toString().getBytes(StandardCharsets.UTF_8));
  }

  private UndoStep decodeStep(String line, Path undoLog) {
    String[] parts = line.split("\t", 3);
    if (parts.length == 3 && parts[0].equals(MOVE_MARKER)) {
      return new SavedMove(decodePath(parts[1], undoLog), decodePath(parts[2], undoLog));
    }
    if (parts.length == 2 && parts[0].equals(FOLDER_MARKER)) {
      return new CreatedFolder(decodePath(parts[1], undoLog));
    }
    throw new MoveFailedException("undo log is damaged: " + undoLog);
  }

  private Path decodePath(String codedPath, Path undoLog) {
    try {
      return Path.of(new String(Base64.getDecoder().decode(codedPath), StandardCharsets.UTF_8));
    } catch (IllegalArgumentException error) {
      throw new MoveFailedException("undo log is damaged: " + undoLog, error);
    }
  }
}

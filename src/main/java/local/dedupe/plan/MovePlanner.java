package local.dedupe.plan;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import local.dedupe.cli.CliArguments;
import local.dedupe.model.DuplicateScanResult;
import local.dedupe.model.ExactCopyGroup;
import local.dedupe.model.FileEntry;
import local.dedupe.model.FileIndex;

/**
 * Decides where each file should go.
 * It only writes the plan. It never moves files.
 */
public final class MovePlanner {

  private static final String KEPT_EXPLANATION = "Kept as the original";
  private static final String DUPLICATE_EXPLANATION = "Exact copy - held in quarantine";
  private static final String SORTED_EXPLANATION = "Sorted by type and date";

  /**
   * Builds the full move plan.
   * How: map paths to file facts, pick one keeper per group, then sort every file.
   * Why: the person must see all moves before slice 4 touches the disk.
   */
  public MovePlan createMovePlan(
      CliArguments userChoices,
      FileIndex scannedFiles,
      DuplicateScanResult duplicateResult) {

    Path scanRoot = userChoices.rootDir();
    Map<Path, FileEntry> fileDetailsByPath = scannedFiles.getScannedFiles().stream()
        .collect(Collectors.toMap(
            file -> scanRoot.resolve(file.relativePath()),
            file -> file,
            (first, second) -> first));

    Set<Path> filesToKeep = new HashSet<>();
    Set<Path> duplicateFilePaths = new HashSet<>();

    for (ExactCopyGroup group : duplicateResult.exactCopies()) {
      duplicateFilePaths.addAll(group.filePaths());
      filesToKeep.add(pickFileToKeep(group.filePaths(), fileDetailsByPath));
    }

    List<PlannedMove> plannedMoves = new ArrayList<>();
    Set<Path> reservedPaths = new HashSet<>();

    List<FileEntry> filesInNameOrder = scannedFiles.getScannedFiles().stream()
        .sorted(Comparator.comparing(file -> file.relativePath().toString()))
        .toList();

    for (FileEntry scannedFile : filesInNameOrder) {
      Path fileToMove = scanRoot.resolve(scannedFile.relativePath());
      Path proposedPath;
      String explanation;

      if (filesToKeep.contains(fileToMove)) {
        proposedPath = normalFolderFor(scanRoot, scannedFile);
        explanation = KEPT_EXPLANATION;
      } else if (duplicateFilePaths.contains(fileToMove)) {
        proposedPath = scanRoot.resolve("quarantine")
            .resolve(scannedFile.relativePath().getFileName());
        explanation = DUPLICATE_EXPLANATION;
      } else {
        proposedPath = normalFolderFor(scanRoot, scannedFile);
        explanation = SORTED_EXPLANATION;
      }

      Path chosenPath = availablePathFor(proposedPath, reservedPaths);
      plannedMoves.add(new PlannedMove(fileToMove, chosenPath, explanation));
    }

    return new MovePlan(plannedMoves);
  }

  /**
   * Picks the file to keep from a duplicate group.
   * How: oldest modified time wins; ties go to shorter path, then name order.
   * Why: a group needs one original before the rest can be quarantined.
   */
  private Path pickFileToKeep(List<Path> duplicatePaths, Map<Path, FileEntry> fileDetailsByPath) {
    return duplicatePaths.stream()
        .min(Comparator
            .comparingLong((Path filePath) -> fileDetailsByPath.get(filePath).modifiedTimeMillis())
            .thenComparingInt(filePath -> filePath.toString().length())
            .thenComparing(Path::toString))
        .orElseThrow();
  }

  /**
   * Builds the normal folder for a sorted file.
   * How: type/Category/date/YYYY-MM/file.
   * Why: keeps the folder predictable for a person browsing later.
   */
  private Path normalFolderFor(Path scanRoot, FileEntry scannedFile) {
    return scanRoot
        .resolve("type")
        .resolve(folderNameForExtension(scannedFile.relativePath()))
        .resolve("date")
        .resolve(monthFolderFromModifiedDate(scannedFile))
        .resolve(scannedFile.relativePath().getFileName());
  }

  /**
   * Turns a file extension into a category folder name.
   * How: read the text after the last dot, lowercase it, map common groups.
   * Why: photos, videos and documents are easier to find when grouped by kind.
   */
  private String folderNameForExtension(Path relativePath) {
    String fileName = relativePath.getFileName().toString();
    int dot = fileName.lastIndexOf('.');
    String extension = dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);

    return switch (extension) {
      case "jpg", "jpeg", "png", "gif", "webp", "bmp", "svg" -> "Images";
      case "mp4", "mkv", "mov", "avi", "webm" -> "Videos";
      case "pdf", "doc", "docx", "txt", "md", "xls", "xlsx", "ppt", "pptx" -> "Documents";
      case "zip", "rar", "7z", "tar", "gz" -> "Archives";
      default -> "Other";
    };
  }

  /**
   * Makes the YYYY-MM folder name.
   * How: convert last-changed milliseconds into the local calendar month.
   * Why: files from the same time end up together.
   */
  private String monthFolderFromModifiedDate(FileEntry scannedFile) {
    return Instant.ofEpochMilli(scannedFile.modifiedTimeMillis())
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .format(DateTimeFormatter.ofPattern("uuuu-MM"));
  }

  /**
   * Finds a free destination name.
   * How: add _1, _2, ... until the path is unused on disk and in the plan.
   * Why: two files with the same name must not overwrite each other.
   */
  private Path availablePathFor(Path proposedPath, Set<Path> reservedPaths) {
    Path chosenPath = proposedPath;
    int suffix = 1;

    while (reservedPaths.contains(chosenPath) || Files.exists(chosenPath)) {
      String fileName = proposedPath.getFileName().toString();
      int dot = fileName.lastIndexOf('.');
      String baseName = dot > 0 ? fileName.substring(0, dot) : fileName;
      String extension = dot > 0 ? fileName.substring(dot) : "";

      chosenPath = proposedPath.resolveSibling(baseName + "_" + suffix + extension);
      suffix++;
    }

    reservedPaths.add(chosenPath);
    return chosenPath;
  }
}

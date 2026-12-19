package local.dedupe.scan;

import java.util.ArrayList;
import java.util.List;
import java.io.IOException;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.FileVisitResult;

import local.dedupe.cli.CliArguments;
import local.dedupe.model.FileEntry;
import local.dedupe.model.FileIndex;

class ScannerVisitor extends SimpleFileVisitor<Path> {
  private final CliArguments arguments;
  private final FileFilter filter;
  private final List<FileEntry> entries = new ArrayList<>();
  private final Counter counter = new Counter();

  ScannerVisitor(CliArguments arguments, FileFilter filter) {
    this.arguments = arguments;
    this.filter = filter;
  }

  @Override
  public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attributes) {
    return filter.accept(arguments, dir, attributes) ? FileVisitResult.CONTINUE : FileVisitResult.SKIP_SUBTREE;
  }

  @Override
  public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
    counter.numFileScanned++;
    collectFile(arguments, file, attributes, entries, counter);
    return FileVisitResult.CONTINUE;
  }

  @Override
  public FileVisitResult visitFileFailed(Path file, IOException exc) {
    counter.numFileSkipped++;
    System.err.println("skip (io): " + file + " — " + exc.getMessage());
    return FileVisitResult.CONTINUE;
  }

  /**
   * Helper method to collect individual file from the folder
   */
  private void collectFile(CliArguments arguments, Path file, BasicFileAttributes attributes, List<FileEntry> entries,
      Counter counter) {

    if (!filter.accept(arguments, file, attributes)) {
      counter.numFileSkipped++;
      return;
    }

    try {
      entries.add(new FileEntry(
          arguments.rootDir().toAbsolutePath().relativize(file),
          attributes.size(),
          Files.getLastModifiedTime(file).toMillis()));
    } catch (IOException e) {
      counter.numFileSkipped++;
      System.err.println("skip (metadata): " + file + " — " + e.getMessage());
    }
  }

  public FileIndex getFileIndex() {
    return new FileIndex(entries, counter.numFileScanned, counter.numFileSkipped);

  }

  private final class Counter {
    private int numFileScanned;
    private int numFileSkipped;
  }
}

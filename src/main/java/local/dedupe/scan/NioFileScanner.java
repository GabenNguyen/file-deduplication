package local.dedupe.scan;

import java.util.Objects;

// Scanning dependencies
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import local.dedupe.cli.CliArguments;
import local.dedupe.error.ScanException;
import local.dedupe.model.FileIndex;

/**
 * Scans the directory tree starting from {@link CliArguments#rootDir()} using
 * the provided {@link FileFilter}.
 * Delegates directory traversal and file collection to {@link ScannerVisitor}
 * through {@link Files#walkFileTree(Path, java.nio.file.FileVisitor)}.
 * Returns a {@link FileIndex} containing the collected file entries and
 * scanning statistics.
 */

public class NioFileScanner implements FileScanner {
  private final FileFilter filter;

  public NioFileScanner(FileFilter filter) {
    this.filter = Objects.requireNonNull(filter, "filter cannot be null");
  }

  @Override
  public FileIndex scan(CliArguments arguments) {

    ScannerVisitor scannerVisitor = new ScannerVisitor(arguments, filter);
    try {
      Files.walkFileTree(arguments.rootDir(), scannerVisitor);
    } catch (IOException e) {
      throw new ScanException("cannot scan " + arguments.rootDir(), e);
    }

    return scannerVisitor.getFileIndex();
  }

}

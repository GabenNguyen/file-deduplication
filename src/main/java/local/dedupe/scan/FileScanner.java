package local.dedupe.scan;

import local.dedupe.cli.CliArguments;
import local.dedupe.model.FileIndex;

/**
 * Scan the directory based on the parsed args
 */
@FunctionalInterface
public interface FileScanner {
  FileIndex scan(CliArguments arguments);
}

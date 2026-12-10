/**
 * Scan the directory based on the parsed args
 */
@FunctionalInterface
interface FileScanner {
  FileIndex scan(CliArguments arguments);
}

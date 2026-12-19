package local.dedupe.scan;

import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

import local.dedupe.cli.CliArguments;

public class DefaultFileFilter implements FileFilter {
  @Override
  public boolean accept(CliArguments arguments, Path path, BasicFileAttributes attributes) {
    if (path.equals(arguments.rootDir()))
      return true; // Keep the start folder.
    if (attributes.isSymbolicLink())
      return false; // Skip shortcuts.
    if (path.getFileName().toString().startsWith("."))
      return false; // Skip hidden names.
    if (attributes.isDirectory()
        && path.getFileName().toString().equals("quarantine"))
      return false; // Skip holding folder.
    if (attributes.isDirectory())
      return true; // Keep other folders.
    return attributes.size() >= arguments.minFileSize(); // Keep big enough files.
  }
}

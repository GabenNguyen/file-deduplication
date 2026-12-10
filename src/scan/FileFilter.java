import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

/**
 * Decides if the scanned files of the current directory is valid or not
 * 
 * @param arg             the argument provided by the user
 * @param currentItemPath the path of the current item being scanned
 * @param fileAttributes  the file metadata
 */
@FunctionalInterface
interface FileFilter {
  boolean accept(CliArguments arg, Path currentItemPath, BasicFileAttributes fileAttributes);
}

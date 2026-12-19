package local.dedupe.hash;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Hashes one file and returns its fingerprint.
 */
@FunctionalInterface
public interface HashOperation {
  /**
   * Hashes one file.
   *
   * @param file the file to hash
   * @return the fingerprint text
   * @throws IOException if the file cannot be read
   */
  String apply(Path file) throws IOException;
}

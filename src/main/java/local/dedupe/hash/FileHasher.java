package local.dedupe.hash;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Makes SHA-256 codes from files.
 * Edge hashing reads only two small parts (start and end). Whole-file hashing
 * reads every byte.
 */
public interface FileHasher {
  String hashEdge(Path file) throws IOException;

  String hashFull(Path file) throws IOException;
}

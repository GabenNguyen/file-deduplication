package local.dedupe.model;

import java.nio.file.Path;
import java.util.List;

/** Files that look alike but are not proven identical. */
public record ReviewCandidateGroup(String edgeHash, long fileSizeBytes, List<Path> filePaths) {
  public ReviewCandidateGroup {
    filePaths = List.copyOf(filePaths);
  }
}

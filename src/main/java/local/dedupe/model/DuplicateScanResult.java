package local.dedupe.model;

import java.util.List;

/** Result of hashing the same-size groups. */
public record DuplicateScanResult(List<ExactCopyGroup> exactCopies, List<ReviewCandidateGroup> candidateGroups) {
  public DuplicateScanResult {
    exactCopies = List.copyOf(exactCopies);
    candidateGroups = List.copyOf(candidateGroups);
  }
}

package local.dedupe.plan;

import java.util.List;

public record MovePlan(List<PlannedMove> plannedMoves) {

  public MovePlan {
    plannedMoves = List.copyOf(plannedMoves); // the list must not be modified once confirmed by the user

  }
}

package local.dedupe.cli;

public enum RunMode {
  DRY_RUN("DRY_RUN"),
  APPLY("APPLY"),
  UNDO("UNDO");

  private final String label;

  RunMode(String label) {
    this.label = label;
  }

  public String getLabel() {
    return label;
  }
}

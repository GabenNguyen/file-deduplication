package local.dedupe.cli;

import java.nio.file.Path;
import java.util.Objects;

public record CliArguments(Path rootDir, long minFileSize, RunMode runMode, boolean skipConfirmation) {

  // Keeps older callers working when they do not pass --yes.
  public CliArguments(Path rootDir, long minFileSize, RunMode runMode) {
    this(rootDir, minFileSize, runMode, false);
  }

  public CliArguments {
    Objects.requireNonNull(rootDir, "Cannot leave the directory empty");
    Objects.requireNonNull(runMode, "Please specify run mode");
  }
}

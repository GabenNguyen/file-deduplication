import java.util.Objects;
import java.nio.file.Path;

record CliArguments(Path rootDir, long minFileSize, RunMode runMode) {

  public CliArguments(Path rootDir, long minFileSize, RunMode runMode) {
    this.rootDir = Objects.requireNonNull(rootDir, "Cannot leave the directory empty");
    this.minFileSize = minFileSize;
    this.runMode = Objects.requireNonNull(runMode, "Please specify run mode");
  }

}

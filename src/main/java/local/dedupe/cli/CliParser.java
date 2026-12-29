package local.dedupe.cli;

import java.nio.file.Files;
import java.nio.file.Path;

import local.dedupe.error.UsageException;

/**
 * Parse the user commands from the terminal
 */
public class CliParser implements ArgumentsParser {
  private static final Path DEFAULT_ROOT_PATH = Path.of("."); // default path would be the current directory
  private static final long DEFAULT_MIN_FILE_SIZE = 0L; // no min file size by default

  @Override
  public CliArguments parse(String[] args) {
    Path root = DEFAULT_ROOT_PATH;
    long defaultMinSize = DEFAULT_MIN_FILE_SIZE;
    RunMode runMode = RunMode.DRY_RUN; // default mode
    boolean skipConfirmation = false;

    for (int argIndex = 0; argIndex < args.length; argIndex++) {
      switch (args[argIndex]) {
        case "--dir", "-d" -> root = Path.of(getRequiredAgrValue(args, ++argIndex, "--dir")); // check if the directory
                                                                                              // is provided or not
        case "--min-size", "-ms" ->
          defaultMinSize = parseFileSize(getRequiredAgrValue(args, ++argIndex, "--min-size")); // similar
        case "--apply", "-a" -> runMode = RunMode.APPLY;
        case "--undo", "-u" -> runMode = RunMode.UNDO;
        case "--yes", "-y" -> skipConfirmation = true;
        default -> throw new UsageException("unknown flag: " + args[argIndex] + "\n" + "usage: " + help());
      }
    }

    // full tidy address
    Path normalisedDir = root.toAbsolutePath().normalize();

    if (!Files.isDirectory(normalisedDir)) {
      throw new UsageException("not a directory: " + normalisedDir);
    }

    // Return the tidy full path so later path lookups match absolute paths.
    return new CliArguments(normalisedDir, defaultMinSize, runMode, skipConfirmation);

  }

  // for --dir and --min-size
  private String getRequiredAgrValue(String[] args, int argReqValueIndex, String flag) {
    if (argReqValueIndex >= args.length) {
      throw new UsageException("missing value for " + flag);
    }
    return args[argReqValueIndex];
  }

  // calculate in byte -> default case would be 1L
  private long getFileSizeMultiplier(String sizeText) {
    if (sizeText.endsWith("KB")) {
      return 1024L;
    } else if (sizeText.endsWith("MB")) {
      return 1024L * 1024;
    } else if (sizeText.endsWith("GB")) {
      return 1024L * 1024 * 1024;
    }

    return 1L;
  }

  private long convertToBytes(String fileSizeText, long multiplier, String originalText) {
    try {
      long fileSize = Long.parseLong(fileSizeText);
      if (fileSize < 0) {
        throw new UsageException("invalid number: " + fileSize + " cannot be negative");
      }

      return Math.multiplyExact(fileSize, multiplier); // fail if too big
    } catch (NumberFormatException | ArithmeticException err) {
      throw new UsageException("invalid [--min-size]: " + originalText, err);
    }

  }

  private long parseFileSize(String sizeText) {
    if (sizeText.isEmpty()) {
      throw new UsageException("must provide a number for [--min-size] flag");
    }

    String normalisedText = sizeText.toUpperCase();

    long multiplier = getFileSizeMultiplier(normalisedText);

    // get the file size
    String fileSizeText = multiplier == 1L ? normalisedText : normalisedText.substring(0, normalisedText.length() - 2);

    return convertToBytes(fileSizeText, multiplier, normalisedText);

  }

  private String help() {
    return "java -cp out local.dedupe.app.Dedupe [--dir PATH] [--min-size N[k|m|g]] [--apply|--undo] [--yes]";
  }
}

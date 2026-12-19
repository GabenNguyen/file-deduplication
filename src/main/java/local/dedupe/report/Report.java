package local.dedupe.report;

import java.io.PrintStream;

import local.dedupe.cli.CliArguments;
import local.dedupe.model.FileIndex;

/**
 * Generate the scan report
 * 
 * @param outputStream the report destination
 * @param args         the arguments the user requested
 * @param fileIndex    the collected files, candidate groups and scan summary
 */
@FunctionalInterface
public interface Report {
  void writeTo(PrintStream outputStream, CliArguments args, FileIndex fileIndex);
}

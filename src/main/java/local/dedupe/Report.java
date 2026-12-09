import java.io.PrintStream;

/**
 * Generate the scan report
 * 
 * @param output    the report destination
 * @param args      the arguments the user requested
 * @param fileIndex the collected files, candidate groups and scan summary
 */
@FunctionalInterface
interface Report {
  void writeTo(PrintStream outputStream, CliArguments args, FileIndex fileIndex);
}

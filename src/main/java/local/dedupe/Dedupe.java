import java.util.Objects;
import java.io.PrintStream;

class Dedupe {
  private final ArgumentsParser parser;
  private final FileScanner scanner;
  private final Report report;
  private final PrintStream output;

  public Dedupe(ArgumentsParser parser, FileScanner scanner, Report report, PrintStream output) {
    this.parser = Objects.requireNonNull(parser, "parser must not be null");
    this.scanner = Objects.requireNonNull(scanner, "scanner must not be null");
    this.report = Objects.requireNonNull(report, "report must not be null");
    this.output = Objects.requireNonNull(output, "output must not be null");
  }

  public static void main(String[] args) {
    try {
      new Dedupe(new CliParser(), new NioFileScanner(new DefaultFileFilter()), new DryRunReport(), System.out)
          .run(args);
    } catch (DedupeException e) {
      System.err.println("error: " + e.getMessage());
      System.exit(2);
    }
  }

  void run(String[] args) {
    CliArguments arguments = parser.parse(args); // 1. Read typed words.
    FileIndex index = scanner.scan(arguments); // 2. Walk the folder.
    report.writeTo(output, arguments, index); // 3. Show results.
  }
}

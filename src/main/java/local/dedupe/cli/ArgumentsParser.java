package local.dedupe.cli;

@FunctionalInterface
public interface ArgumentsParser {
  CliArguments parse(String[] args);
}

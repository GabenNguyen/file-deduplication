package local.dedupe.report;

import local.dedupe.cli.CliArguments;
import local.dedupe.plan.MovePlan;

import java.io.PrintStream;

@FunctionalInterface
public interface PlanReporter {

  /**
   * Writes a move plan somewhere readable.
   * How: the implementation decides the format; this only promises the call.
   * Why: the app should not care if output is screen, file or test buffer.
   */
  void writePlan(PrintStream output, CliArguments args, MovePlan movePlan);
}

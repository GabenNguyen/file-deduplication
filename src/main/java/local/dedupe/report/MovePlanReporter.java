package local.dedupe.report;

import java.io.PrintStream;
import java.nio.file.Path;

import local.dedupe.cli.CliArguments;
import local.dedupe.plan.MovePlan;
import local.dedupe.plan.PlannedMove;

/**
 * Prints the move plan in plain English.
 */
public class MovePlanReporter implements PlanReporter {

  /**
   * Prints the whole move plan.
   * How: show a title, then one block for each planned move.
   * Why: the person checks the plan before anything is moved.
   */
  @Override
  public void writePlan(PrintStream output, CliArguments userChoices, MovePlan movePlan) {
    printTitle(output, userChoices);
    output.println();

    if (movePlan.plannedMoves().isEmpty()) {
      output.println("No moves were planned.");
    } else {
      for (PlannedMove move : movePlan.plannedMoves()) {
        printPlannedMove(output, userChoices, move);
      }
    }

    output.println();
    output.println("End of plan. No files were moved.");
  }

  /**
   * Prints the folder and mode at the top.
   * How: read the two values from the user choices.
   * Why: it reminds the reader this is only a preview.
   */
  private void printTitle(PrintStream output, CliArguments userChoices) {
    output.println("==================================================");
    output.println("  MOVE PLAN - PREVIEW ONLY");
    output.println("==================================================");
    output.println();
    output.println("Folder :  " + userChoices.rootDir());
    output.println("Mode   :  " + userChoices.runMode().getLabel() + "  (nothing is moved)");
  }

  /**
   * Prints one planned move.
   * How: show why it was chosen, then where it is and where it would go.
   * Why: the person can see what changes and decide if it looks right.
   */
  private void printPlannedMove(PrintStream output, CliArguments userChoices, PlannedMove move) {
    output.println();
    output.println("  " + move.explanation());
    output.println("     from: " + pathShownToUser(userChoices, move.sourcePath()));
    output.println("       to: " + pathShownToUser(userChoices, move.destinationPath()));
  }

  /**
   * Shortens a full path.
   * How: remove the scanned folder from the front.
   * Why: short paths are easier to read in a report.
   */
  private String pathShownToUser(CliArguments userChoices, Path fullPath) {
    return userChoices.rootDir().relativize(fullPath).toString();
  }
}

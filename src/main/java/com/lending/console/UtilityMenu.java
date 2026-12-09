package com.lending.console;

import com.lending.model.UtilityRun;
import com.lending.service.CoreDataPushUtility;
import com.lending.service.OverdueReviewUtility;
import com.lending.service.UtilityRunRecorder;

import java.util.ArrayList;
import java.util.List;

/** 7. Background Utilities - run them now (same code as the scheduler) and view their log. */
public class UtilityMenu {

    private static final int HISTORY_ROWS = 20;

    private final ConsoleInput input;
    private final OverdueReviewUtility overdueReviewUtility;
    private final CoreDataPushUtility coreDataPushUtility;
    private final UtilityRunRecorder runRecorder;

    public UtilityMenu(ConsoleInput input, OverdueReviewUtility overdueReviewUtility,
                       CoreDataPushUtility coreDataPushUtility, UtilityRunRecorder runRecorder) {
        this.input = input;
        this.overdueReviewUtility = overdueReviewUtility;
        this.coreDataPushUtility = coreDataPushUtility;
        this.runRecorder = runRecorder;
    }

    public void show() {
        while (true) {
            ConsolePrinter.header("BACKGROUND UTILITIES");
            System.out.println("1. Run Overdue Review Utility Now");
            System.out.println("2. Run Core Banking Push Now");
            System.out.println("3. View Utility Execution History");
            System.out.println("0. Back");
            int choice = input.readMenuChoice();
            if (choice == 0) {
                return;
            }
            try {
                switch (choice) {
                    case 1 -> printRunSummary(overdueReviewUtility.run(UtilityRun.TRIGGER_MANUAL));
                    case 2 -> printRunSummary(coreDataPushUtility.run(UtilityRun.TRIGGER_MANUAL));
                    case 3 -> printHistory();
                    default -> System.out.println("Invalid choice. Please enter a number from the menu.");
                }
            } catch (Exception e) {
                ConsolePrinter.error(e);
            }
        }
    }

    /** Also used by Main to report scheduled runs. */
    public static void printRunSummary(UtilityRun run) {
        System.out.println();
        System.out.println("[" + run.getUtilityName() + " | " + run.getTriggeredBy() + "] result: " + run.getResult()
                + ", business date " + run.getBusinessDate());
        if (OverdueReviewUtility.UTILITY_NAME.equals(run.getUtilityName())) {
            System.out.println("  Pending reviews checked : " + run.getApplicationsProcessed());
            System.out.println("  New overdue alerts      : " + run.getAlertsCreated());
            System.out.println("  CSV file                : " + (run.getOutputFile() == null ? "-" : run.getOutputFile()));
        } else {
            System.out.println("  Applications pushed to NG_CORE_BANKING and moved to EXIT: "
                    + run.getApplicationsProcessed());
        }
        if (run.getErrorMessage() != null) {
            System.out.println("  Errors: " + run.getErrorMessage());
        }
    }

    private void printHistory() throws Exception {
        List<UtilityRun> runs = runRecorder.findRecentRuns(HISTORY_ROWS);
        if (runs.isEmpty()) {
            System.out.println("No utility runs recorded yet.");
            return;
        }
        List<List<String>> rows = new ArrayList<>();
        for (UtilityRun run : runs) {
            rows.add(List.of(String.valueOf(run.getRunId()), run.getUtilityName(), run.getTriggeredBy(),
                    String.valueOf(run.getBusinessDate()), String.valueOf(run.getStartedAt()),
                    String.valueOf(run.getCompletedAt()), run.getResult(),
                    String.valueOf(run.getApplicationsProcessed()), String.valueOf(run.getAlertsCreated()),
                    run.getErrorMessage() == null ? "-" : run.getErrorMessage()));
        }
        ConsolePrinter.printTable(List.of("Run", "Utility", "Trigger", "Business Date", "Started", "Completed",
                "Result", "Processed", "Alerts", "Error"), rows);
    }
}

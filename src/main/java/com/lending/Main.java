package com.lending;

import com.lending.console.ConsoleInput;
import com.lending.console.MainMenu;
import com.lending.console.UtilityMenu;
import com.lending.model.UtilityRun;
import com.lending.service.CoreDataPushUtility;
import com.lending.service.OverdueReviewUtility;
import com.lending.util.AppConfig;
import com.lending.util.BusinessDateUtil;
import com.lending.util.DatabaseUtil;
import com.lending.util.UtilityScheduler;

import java.sql.SQLException;
import java.util.List;
import java.util.Scanner;

/**
 * Entry point. Startup order:
 *   1. load and validate configuration (stop with a clear message if anything is wrong)
 *   2. check the database is reachable and the schema exists
 *   3. start the two background utilities
 *   4. show the main menu
 *   5. on exit, stop the scheduler cleanly
 */
public class Main {

    public static void main(String[] args) {
        exitIfConfigurationInvalid();
        exitIfDatabaseUnavailable();

        OverdueReviewUtility overdueReviewUtility = new OverdueReviewUtility();
        CoreDataPushUtility coreDataPushUtility = new CoreDataPushUtility();
        UtilityScheduler scheduler = new UtilityScheduler(
                () -> UtilityMenu.printRunSummary(overdueReviewUtility.run(UtilityRun.TRIGGER_SCHEDULER)),
                () -> {
                    UtilityRun run = coreDataPushUtility.run(UtilityRun.TRIGGER_SCHEDULER);
                    if (run != null) {   // null = nothing was waiting, stay quiet
                        UtilityMenu.printRunSummary(run);
                    }
                });
        // Stops the scheduler even if the program is ended with Ctrl+C or the input stream closes.
        Runtime.getRuntime().addShutdownHook(new Thread(scheduler::shutdown));

        System.out.println("Connected to database. Business date: " + BusinessDateUtil.today());
        System.out.println("Overdue review utility scheduled daily at " + AppConfig.getString("utility.review.time")
                + "; CoreDataPush runs every " + AppConfig.getString("utility.core.push.interval.seconds")
                + " seconds.");
        scheduler.start();

        Scanner scanner = new Scanner(System.in);
        new MainMenu(new ConsoleInput(scanner), overdueReviewUtility, coreDataPushUtility).show();

        scheduler.shutdown();
        System.out.println("Background utilities stopped. Goodbye!");
    }

    private static void exitIfConfigurationInvalid() {
        AppConfig.load();
        List<String> configErrors = AppConfig.validate();
        if (configErrors.isEmpty()) {
            return;
        }
        System.out.println("Configuration problems found in application.properties:");
        for (String error : configErrors) {
            System.out.println("  - " + error);
        }
        System.exit(1);
    }

    private static void exitIfDatabaseUnavailable() {
        try {
            DatabaseUtil.verifySchema();
        } catch (SQLException e) {
            System.out.println("Cannot use the database at " + AppConfig.getString("db.url"));
            System.out.println("Reason: " + e.getMessage());
            System.out.println("Check that MySQL is running, the credentials in application.properties "
                    + "(or application-local.properties) are correct, and sql/schema.sql has been run.");
            System.exit(1);
        }
    }
}

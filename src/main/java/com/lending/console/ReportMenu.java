package com.lending.console;

import com.lending.model.ApplicationStatus;
import com.lending.model.LoanProduct;
import com.lending.service.ReportService;
import com.lending.service.ReportService.DisbursementGrouping;

import java.time.LocalDate;

/** 6. Reports - the six SQL reports from reports.sql */
public class ReportMenu {

    private final ConsoleInput input;
    private final ReportService reportService;

    public ReportMenu(ConsoleInput input, ReportService reportService) {
        this.input = input;
        this.reportService = reportService;
    }

    public void show() {
        while (true) {
            ConsolePrinter.header("REPORTS");
            System.out.println("1. Application Register");
            System.out.println("2. Product Pipeline");
            System.out.println("3. Disbursement Report (Daily / Monthly / Quarterly / Branch)");
            System.out.println("4. Overdue Reviews");
            System.out.println("5. Customers Without Disbursement");
            System.out.println("6. Repeat Applicants");
            System.out.println("0. Back");
            int choice = input.readMenuChoice();
            if (choice == 0) {
                return;
            }
            try {
                switch (choice) {
                    case 1 -> applicationRegister();
                    case 2 -> {
                        ConsolePrinter.printReport(reportService.pipelineByProductAndStatus());
                        ConsolePrinter.printReport(reportService.pipelineByBranchAndProduct());
                    }
                    case 3 -> disbursementReport();
                    case 4 -> ConsolePrinter.printReport(reportService.overdueReviews());
                    case 5 -> ConsolePrinter.printReport(reportService.customersWithoutDisbursement());
                    case 6 -> ConsolePrinter.printReport(reportService.repeatApplicants());
                    default -> System.out.println("Invalid choice. Please enter a number from the menu.");
                }
            } catch (Exception e) {
                ConsolePrinter.error(e);
            }
        }
    }

    private void applicationRegister() throws Exception {
        LoanProduct product = chooseProduct();
        ApplicationStatus status = chooseStatus();
        ConsolePrinter.printReport(reportService.applicationRegister(product, status));
    }

    private void disbursementReport() throws Exception {
        LocalDate start = input.readDate("Start date (yyyy-MM-dd): ");
        LocalDate end = input.readDate("End date   (yyyy-MM-dd): ");
        System.out.println("Group by: 1. Daily  2. Monthly  3. Quarterly  4. Branch-wise  5. All of these");
        int choice = input.readMenuChoice();
        if (choice == 5) {
            for (DisbursementGrouping grouping : DisbursementGrouping.values()) {
                ConsolePrinter.printReport(reportService.disbursements(start, end, grouping));
            }
        } else if (choice >= 1 && choice <= DisbursementGrouping.values().length) {
            DisbursementGrouping grouping = DisbursementGrouping.values()[choice - 1];
            ConsolePrinter.printReport(reportService.disbursements(start, end, grouping));
        } else {
            System.out.println("Invalid choice.");
        }
    }

    /** null means "all products". */
    private LoanProduct chooseProduct() {
        while (true) {
            String value = input.readLine("Product filter (0 = ALL, 1 = PERSONAL, 2 = EDUCATION) [0]: ");
            if (value.isEmpty() || value.equals("0")) {
                return null;
            }
            if (value.equals("1")) {
                return LoanProduct.PERSONAL;
            }
            if (value.equals("2")) {
                return LoanProduct.EDUCATION;
            }
            System.out.println("  Please enter 0, 1 or 2.");
        }
    }

    /** null means "all statuses". */
    private ApplicationStatus chooseStatus() {
        ApplicationStatus[] statuses = ApplicationStatus.values();
        StringBuilder options = new StringBuilder("Status filter: 0 = ALL");
        for (int i = 0; i < statuses.length; i++) {
            options.append(", ").append(i + 1).append(" = ").append(statuses[i]);
        }
        System.out.println(options);
        while (true) {
            String value = input.readLine("Status filter [0]: ");
            if (value.isEmpty() || value.equals("0")) {
                return null;
            }
            try {
                int index = Integer.parseInt(value) - 1;
                if (index >= 0 && index < statuses.length) {
                    return statuses[index];
                }
            } catch (NumberFormatException e) {
                // invalid number: message below
            }
            System.out.println("  Please enter a number between 0 and " + statuses.length + ".");
        }
    }
}

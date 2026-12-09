package com.lending.console;

import com.lending.model.ApplicationStatus;
import com.lending.model.Disbursement;
import com.lending.service.DisbursementConfirmation;
import com.lending.service.DisbursementService;
import com.lending.service.LoanApplicationService;
import com.lending.util.CurrencyFormatter;

/** 5. Loan Disbursement (simulated) */
public class DisbursementMenu {

    private static final String LINE = "========================================";

    private final ConsoleInput input;
    private final LoanApplicationService applicationService;
    private final DisbursementService disbursementService;
    private final ApplicationDetails details;

    public DisbursementMenu(ConsoleInput input, LoanApplicationService applicationService,
                            DisbursementService disbursementService, ApplicationDetails details) {
        this.input = input;
        this.applicationService = applicationService;
        this.disbursementService = disbursementService;
        this.details = details;
    }

    public void show() {
        while (true) {
            ConsolePrinter.header("LOAN DISBURSEMENT (SIMULATED)");
            System.out.println("1. List Approved Applications (ready to disburse)");
            System.out.println("2. Disburse Loan");
            System.out.println("3. View Application / Disbursement Details");
            System.out.println("4. Rollback Demo: simulate a failure during disbursement");
            System.out.println("0. Back");
            int choice = input.readMenuChoice();
            if (choice == 0) {
                return;
            }
            try {
                switch (choice) {
                    case 1 -> ApplicationView.printApplicationList(
                            applicationService.listByStatus(ApplicationStatus.APPROVED));
                    case 2 -> disburse(false);
                    case 3 -> details.print(input.readRequired("Application number: "));
                    case 4 -> disburse(true);
                    default -> System.out.println("Invalid choice. Please enter a number from the menu.");
                }
            } catch (Exception e) {
                ConsolePrinter.error(e);
            }
        }
    }

    private void disburse(boolean simulateFailure) throws Exception {
        if (simulateFailure) {
            System.out.println("The disbursement row will be inserted, then an error is raised before the");
            System.out.println("status update. The whole transaction must roll back - check option 3 afterwards.");
        }
        String number = input.readRequired("Application number: ");
        String reference = input.readOptional("Disbursement reference (Enter = auto-generate): ");
        String userCode = input.readRequired("Your user code (e.g. OPS01): ");
        try {
            DisbursementConfirmation confirmation =
                    disbursementService.disburse(number, reference, userCode, simulateFailure);
            printConfirmation(confirmation);
        } catch (IllegalStateException e) {
            if (!simulateFailure) {
                throw e;
            }
            System.out.println();
            System.out.println("Failure raised: " + e.getMessage());
            System.out.println("Transaction ROLLED BACK: no disbursement saved, status still APPROVED, no history added.");
        }
    }

    private void printConfirmation(DisbursementConfirmation confirmation) {
        Disbursement disbursement = confirmation.getDisbursement();
        System.out.println();
        System.out.println(LINE);
        System.out.println("       DISBURSEMENT SUCCESSFUL");
        System.out.println(LINE);
        System.out.println("Application No : " + confirmation.getApplicationNumber());
        System.out.println("Customer       : " + confirmation.getCustomerName());
        System.out.println("Amount         : " + CurrencyFormatter.formatInr(disbursement.getAmount()));
        System.out.println("Reference      : " + disbursement.getReference());
        System.out.println("Date           : " + disbursement.getDisbursedAt().toLocalDate());
        System.out.println("Status         : " + ApplicationStatus.DISBURSED);
        System.out.println(LINE);
    }
}

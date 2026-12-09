package com.lending.console;

import com.lending.model.ApplicationStatus;
import com.lending.service.LoanApplicationService;
import com.lending.service.ReviewService;

import java.nio.file.Path;

/** 4. Credit Approval (final approval of CREDIT_APPROVAL applications + Application Form) */
public class CreditApprovalMenu {

    private final ConsoleInput input;
    private final LoanApplicationService applicationService;
    private final ReviewService reviewService;
    private final ApplicationDetails details;

    public CreditApprovalMenu(ConsoleInput input, LoanApplicationService applicationService,
                              ReviewService reviewService, ApplicationDetails details) {
        this.input = input;
        this.applicationService = applicationService;
        this.reviewService = reviewService;
        this.details = details;
    }

    public void show() {
        while (true) {
            ConsolePrinter.header("CREDIT APPROVAL");
            System.out.println("1. List Applications Awaiting Credit Approval");
            System.out.println("2. View Application and Customer Details");
            System.out.println("3. Credit Approve (generates Application Form)");
            System.out.println("4. Credit Reject");
            System.out.println("5. Regenerate Application Form");
            System.out.println("0. Back");
            int choice = input.readMenuChoice();
            if (choice == 0) {
                return;
            }
            try {
                switch (choice) {
                    case 1 -> ApplicationView.printApplicationList(
                            applicationService.listByStatus(ApplicationStatus.CREDIT_APPROVAL));
                    case 2 -> details.print(input.readRequired("Application number: "));
                    case 3 -> approve();
                    case 4 -> reject();
                    case 5 -> regenerate();
                    default -> System.out.println("Invalid choice. Please enter a number from the menu.");
                }
            } catch (Exception e) {
                ConsolePrinter.error(e);
            }
        }
    }

    private void approve() throws Exception {
        String number = input.readRequired("Application number: ");
        String approverCode = input.readRequired("Credit officer code (e.g. CRD01): ");
        String remarks = input.readOptional("Remarks (optional): ");
        Path form = reviewService.creditApprove(number, approverCode, remarks);
        ConsolePrinter.success(number + " credit approved (status APPROVED). Approved amount = requested amount.");
        System.out.println("Application Form generated: " + form.toAbsolutePath());
    }

    private void reject() throws Exception {
        String number = input.readRequired("Application number: ");
        String approverCode = input.readRequired("Credit officer code (e.g. CRD01): ");
        String reason = input.readLine("Rejection reason (required): ");
        reviewService.creditReject(number, approverCode, reason);
        ConsolePrinter.success(number + " rejected at credit approval (status REJECTED).");
    }

    private void regenerate() throws Exception {
        String number = input.readRequired("Application number: ");
        Path form = reviewService.regenerateApplicationForm(number);
        ConsolePrinter.success("Application Form written to " + form.toAbsolutePath());
    }
}

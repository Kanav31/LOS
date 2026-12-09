package com.lending.console;

import com.lending.model.ApplicationStatus;
import com.lending.service.LoanApplicationService;
import com.lending.service.ReviewService;

/** 3. Application Review (reviewer decision on UNDER_REVIEW applications) */
public class ReviewMenu {

    private final ConsoleInput input;
    private final LoanApplicationService applicationService;
    private final ReviewService reviewService;
    private final ApplicationDetails details;

    public ReviewMenu(ConsoleInput input, LoanApplicationService applicationService,
                      ReviewService reviewService, ApplicationDetails details) {
        this.input = input;
        this.applicationService = applicationService;
        this.reviewService = reviewService;
        this.details = details;
    }

    public void show() {
        while (true) {
            ConsolePrinter.header("APPLICATION REVIEW");
            System.out.println("1. List Applications Under Review");
            System.out.println("2. View Application, Customer and Eligibility");
            System.out.println("3. Approve (send to Credit Approval)");
            System.out.println("4. Reject");
            System.out.println("0. Back");
            int choice = input.readMenuChoice();
            if (choice == 0) {
                return;
            }
            try {
                switch (choice) {
                    case 1 -> ApplicationView.printApplicationList(
                            applicationService.listByStatus(ApplicationStatus.UNDER_REVIEW));
                    case 2 -> details.print(input.readRequired("Application number: "));
                    case 3 -> approve();
                    case 4 -> reject();
                    default -> System.out.println("Invalid choice. Please enter a number from the menu.");
                }
            } catch (Exception e) {
                ConsolePrinter.error(e);
            }
        }
    }

    private void approve() throws Exception {
        String number = input.readRequired("Application number: ");
        String reviewerCode = input.readRequired("Reviewer code (e.g. REV01): ");
        String remarks = input.readOptional("Remarks (optional): ");
        reviewService.reviewerApprove(number, reviewerCode, remarks);
        ConsolePrinter.success(number + " approved by reviewer and moved to CREDIT_APPROVAL. "
                + "Requested amount and tenure are unchanged.");
    }

    private void reject() throws Exception {
        String number = input.readRequired("Application number: ");
        String reviewerCode = input.readRequired("Reviewer code (e.g. REV01): ");
        // Not readRequired on purpose: the service itself rejects a missing reason,
        // so the "missing rejection reason" rule can be demonstrated.
        String reason = input.readLine("Rejection reason (required): ");
        reviewService.reviewerReject(number, reviewerCode, reason);
        ConsolePrinter.success(number + " rejected by reviewer (status REJECTED).");
    }
}

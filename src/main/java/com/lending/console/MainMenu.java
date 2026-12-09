package com.lending.console;

import com.lending.service.CoreDataPushUtility;
import com.lending.service.CustomerService;
import com.lending.service.DisbursementService;
import com.lending.service.LoanApplicationService;
import com.lending.service.OverdueReviewUtility;
import com.lending.service.ReportService;
import com.lending.service.ReviewService;
import com.lending.service.UtilityRunRecorder;
import com.lending.util.BusinessDateUtil;

/** The top-level menu. Each option opens its own sub-menu class. */
public class MainMenu {

    private final ConsoleInput input;
    private final LoanApplicationService applicationService;
    private final CustomerMenu customerMenu;
    private final LoanApplicationMenu applicationMenu;
    private final ReviewMenu reviewMenu;
    private final CreditApprovalMenu creditApprovalMenu;
    private final DisbursementMenu disbursementMenu;
    private final ReportMenu reportMenu;
    private final UtilityMenu utilityMenu;

    /**
     * Creates the services and all sub-menus. The services hold no state, so one instance
     * of each is shared by all menus. The two utilities are passed in because the
     * background scheduler in Main must use the very same objects.
     */
    public MainMenu(ConsoleInput input, OverdueReviewUtility overdueReviewUtility,
                    CoreDataPushUtility coreDataPushUtility) {
        CustomerService customerService = new CustomerService();
        LoanApplicationService loanApplicationService = new LoanApplicationService();
        DisbursementService disbursementService = new DisbursementService();
        ReviewService reviewService = new ReviewService();
        ApplicationDetails details = new ApplicationDetails(customerService, loanApplicationService, disbursementService);

        this.input = input;
        this.applicationService = loanApplicationService;
        this.customerMenu = new CustomerMenu(input, customerService);
        this.applicationMenu = new LoanApplicationMenu(input, customerService, loanApplicationService, details);
        this.reviewMenu = new ReviewMenu(input, loanApplicationService, reviewService, details);
        this.creditApprovalMenu = new CreditApprovalMenu(input, loanApplicationService, reviewService, details);
        this.disbursementMenu = new DisbursementMenu(input, loanApplicationService, disbursementService, details);
        this.reportMenu = new ReportMenu(input, new ReportService());
        this.utilityMenu = new UtilityMenu(input, overdueReviewUtility, coreDataPushUtility, new UtilityRunRecorder());
    }

    public void show() {
        while (true) {
            ConsolePrinter.header("MINI LOAN ORIGINATION SYSTEM");
            System.out.println("Business date: " + BusinessDateUtil.today());
            System.out.println();
            System.out.println("1. Customer Management");
            System.out.println("2. Loan Application Management");
            System.out.println("3. Application Review");
            System.out.println("4. Credit Approval");
            System.out.println("5. Loan Disbursement");
            System.out.println("6. Reports");
            System.out.println("7. Background Utilities");
            System.out.println("8. View Application History");
            System.out.println("0. Exit");
            System.out.println();
            int choice = input.readMenuChoice();
            switch (choice) {
                case 0 -> {
                    return;
                }
                case 1 -> customerMenu.show();
                case 2 -> applicationMenu.show();
                case 3 -> reviewMenu.show();
                case 4 -> creditApprovalMenu.show();
                case 5 -> disbursementMenu.show();
                case 6 -> reportMenu.show();
                case 7 -> utilityMenu.show();
                case 8 -> showHistory();
                default -> System.out.println("Invalid choice. Please enter a number from 0 to 8.");
            }
        }
    }

    private void showHistory() {
        try {
            String number = input.readRequired("Application number: ");
            ApplicationView.printHistory(number, applicationService.getHistory(number));
        } catch (Exception e) {
            ConsolePrinter.error(e);
        }
    }
}

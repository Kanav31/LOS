package com.lending.console;

import com.lending.model.ApplicationHistory;
import com.lending.model.Customer;
import com.lending.model.Disbursement;
import com.lending.model.EligibilityResult;
import com.lending.model.LoanApplication;
import com.lending.util.BusinessDateUtil;
import com.lending.util.CurrencyFormatter;

import java.util.ArrayList;
import java.util.List;

/** Printing of customers and applications, shared by several menus. */
public final class ApplicationView {

    private ApplicationView() {
    }

    public static void printCustomer(Customer customer) {
        ConsolePrinter.subHeader("Customer");
        ConsolePrinter.field("Customer ID", customer.getCustomerId());
        ConsolePrinter.field("Name", customer.getName());
        ConsolePrinter.field("Date of Birth", customer.getDateOfBirth());
        ConsolePrinter.field("Age (business date)",
                BusinessDateUtil.calculateAge(customer.getDateOfBirth(), BusinessDateUtil.today()) + " years");
        ConsolePrinter.field("Mobile", customer.getMobile());
        ConsolePrinter.field("Address", customer.getAddress());
        ConsolePrinter.field("KYC Details", customer.getKycDetails());
    }

    public static void printCustomerList(List<Customer> customers) {
        if (customers.isEmpty()) {
            ConsolePrinter.info("No customers found.");
            return;
        }
        List<List<String>> rows = new ArrayList<>();
        for (Customer customer : customers) {
            rows.add(List.of(String.valueOf(customer.getCustomerId()), customer.getName(),
                    String.valueOf(customer.getDateOfBirth()), customer.getMobile()));
        }
        ConsolePrinter.printTable(List.of("Customer ID", "Name", "Date of Birth", "Mobile"), rows);
    }

    public static void printApplicationList(List<LoanApplication> applications) {
        if (applications.isEmpty()) {
            ConsolePrinter.info("No applications found.");
            return;
        }
        List<List<String>> rows = new ArrayList<>();
        for (LoanApplication application : applications) {
            rows.add(List.of(application.getApplicationNumber(), String.valueOf(application.getCustomerId()),
                    application.getProduct().name(), application.getBranchCode(),
                    CurrencyFormatter.formatIndian(application.getRequestedAmount()),
                    CurrencyFormatter.formatIndian(application.getProposedEmi()),
                    application.getStatus().name()));
        }
        ConsolePrinter.printTable(List.of("Application No", "Cust ID", "Product", "Branch",
                "Requested (INR)", "EMI (INR)", "Status"), rows);
    }

    /** Full details: application, assessment, decisions and disbursement (if any). */
    public static void printApplication(LoanApplication application, Disbursement disbursement) {
        ConsolePrinter.subHeader("Application " + application.getApplicationNumber());
        ConsolePrinter.field("Status", application.getStatus());
        ConsolePrinter.field("Customer ID", application.getCustomerId());
        ConsolePrinter.field("Product", application.getProduct());
        ConsolePrinter.field("Branch", application.getBranchCode() + " - " + application.getBranchName());
        ConsolePrinter.field("Requested Amount", CurrencyFormatter.formatInr(application.getRequestedAmount()));
        ConsolePrinter.field("Tenure", application.getTenureMonths() == null ? null
                : application.getTenureMonths() + " months");
        ConsolePrinter.field("Monthly Net Income", CurrencyFormatter.formatInr(application.getMonthlyIncome()));
        ConsolePrinter.field("Existing Obligations",
                CurrencyFormatter.formatInr(application.getExistingMonthlyObligations()));
        ConsolePrinter.field("Created", application.getCreatedAt() + " by " + application.getCreatedBy());

        if (application.getSubmittedAt() != null) {
            ConsolePrinter.subHeader("Eligibility Assessment (stored at submission)");
            ConsolePrinter.field("Submitted At", application.getSubmittedAt());
            ConsolePrinter.field("Annual Interest Rate", CurrencyFormatter.formatPercent(application.getAnnualInterestRate()));
            ConsolePrinter.field("Proposed EMI", CurrencyFormatter.formatInr(application.getProposedEmi()));
            ConsolePrinter.field("FOIR", CurrencyFormatter.formatPercent(application.getFoirPercentage()));
            ConsolePrinter.field("Eligible", Boolean.TRUE.equals(application.getEligible()) ? "YES" : "NO");
            printReasons(application.getEligibilityReasons());
        }
        printDecisions(application);
        if (disbursement != null) {
            ConsolePrinter.subHeader("Disbursement");
            ConsolePrinter.field("Reference", disbursement.getReference());
            ConsolePrinter.field("Amount", CurrencyFormatter.formatInr(disbursement.getAmount()));
            ConsolePrinter.field("Disbursed At", disbursement.getDisbursedAt() + " by " + disbursement.getDisbursedBy());
        }
    }

    public static void printEligibilityResult(String applicationNumber, EligibilityResult result) {
        ConsolePrinter.subHeader("Eligibility Assessment for " + applicationNumber);
        ConsolePrinter.field("Annual Interest Rate", CurrencyFormatter.formatPercent(result.getAnnualInterestRate()));
        ConsolePrinter.field("Proposed EMI", CurrencyFormatter.formatInr(result.getEmi()));
        ConsolePrinter.field("FOIR", CurrencyFormatter.formatPercent(result.getFoirPercentage()));
        System.out.println();
        if (result.isEligible()) {
            System.out.println("Application is ELIGIBLE and has moved to UNDER_REVIEW.");
            return;
        }
        System.out.println("Application REJECTED.");
        System.out.println();
        System.out.println("Reasons:");
        List<String> reasons = result.getFailedReasons();
        for (int i = 0; i < reasons.size(); i++) {
            System.out.println((i + 1) + ". " + reasons.get(i));
        }
    }

    public static void printHistory(String applicationNumber, List<ApplicationHistory> history) {
        ConsolePrinter.subHeader("History of " + applicationNumber);
        List<List<String>> rows = new ArrayList<>();
        for (ApplicationHistory entry : history) {
            rows.add(List.of(String.valueOf(entry.getPerformedAt()), entry.getAction(),
                    entry.getOldStatus() == null ? "-" : entry.getOldStatus().name(),
                    entry.getNewStatus().name(), entry.getPerformedBy(),
                    entry.getRemarks() == null ? "-" : entry.getRemarks()));
        }
        ConsolePrinter.printTable(List.of("Performed At", "Action", "Old Status", "New Status", "By", "Remarks"), rows);
    }

    private static void printDecisions(LoanApplication application) {
        if (application.getDecidedAt() != null) {
            ConsolePrinter.subHeader("Review Decision");
            ConsolePrinter.field("Reviewer", application.getReviewerCode());
            ConsolePrinter.field("Decided At", application.getDecidedAt());
            ConsolePrinter.field("Reason / Remarks", application.getDecisionReason());
        }
        if (application.getCreditDecidedAt() != null) {
            ConsolePrinter.subHeader("Credit Decision");
            ConsolePrinter.field("Decided By", application.getCreditDecidedBy());
            ConsolePrinter.field("Decided At", application.getCreditDecidedAt());
            ConsolePrinter.field("Reason / Remarks", application.getCreditDecisionReason());
            ConsolePrinter.field("Approved Amount", CurrencyFormatter.formatInr(application.getApprovedAmount()));
            ConsolePrinter.field("Application Form", application.getApplicationFormPath());
        }
    }

    private static void printReasons(String reasonsText) {
        if (reasonsText == null) {
            return;
        }
        String[] reasons = reasonsText.split(" \\| ");
        System.out.println("Failed Rules:");
        for (int i = 0; i < reasons.length; i++) {
            System.out.println("  " + (i + 1) + ". " + reasons[i]);
        }
    }
}

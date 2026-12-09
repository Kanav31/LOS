package com.lending.util;

import com.lending.model.Customer;
import com.lending.model.LoanApplication;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Generates the Application Form (a formatted text file) after credit approval.
 *
 * The file is written in two steps so it stays consistent with the database:
 *   1. writeTempFile()  - before the database commit, write  LOAN-...txt.tmp
 *   2. publish()        - after the commit succeeds, rename it to LOAN-...txt
 * If the transaction rolls back, the service deletes the .tmp file instead.
 */
public final class ApplicationFormGenerator {

    private static final String TEMP_SUFFIX = ".tmp";
    private static final String LINE = "=".repeat(60);
    private static final String THIN_LINE = "-".repeat(60);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private ApplicationFormGenerator() {
    }

    /** Where the final form for this application is stored, e.g. output/application-forms/LOAN-...txt */
    public static Path finalPath(String applicationNumber) {
        return Paths.get(AppConfig.getString("output.forms.directory"), applicationNumber + ".txt");
    }

    public static Path writeTempFile(LoanApplication application, Customer customer) throws IOException {
        Path finalFile = finalPath(application.getApplicationNumber());
        Files.createDirectories(finalFile.toAbsolutePath().getParent());
        Path tempFile = finalFile.resolveSibling(finalFile.getFileName() + TEMP_SUFFIX);
        Files.writeString(tempFile, buildFormText(application, customer));
        return tempFile;
    }

    /** Renames the .tmp file to its final name (replacing an older copy if one exists). */
    public static Path publish(Path tempFile) throws IOException {
        String fileName = tempFile.getFileName().toString();
        Path finalFile = tempFile.resolveSibling(fileName.substring(0, fileName.length() - TEMP_SUFFIX.length()));
        return Files.move(tempFile, finalFile, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Deletes a leftover temporary file. Problems are reported, not hidden. */
    public static void deleteTempFile(Path tempFile) {
        if (tempFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(tempFile);
        } catch (IOException e) {
            System.err.println("WARNING: could not delete temporary form " + tempFile + ": " + e.getMessage());
        }
    }

    public static String buildFormText(LoanApplication application, Customer customer) {
        StringBuilder form = new StringBuilder();
        form.append(LINE).append('\n');
        form.append("              LOAN APPLICATION FORM\n");
        form.append("        Mini Loan Origination System (Simulated)\n");
        form.append(LINE).append('\n');
        row(form, "Application No", application.getApplicationNumber());
        row(form, "Status", String.valueOf(application.getStatus()));
        row(form, "Branch", application.getBranchCode() + " - " + application.getBranchName());

        section(form, "APPLICANT DETAILS");
        row(form, "Customer ID", String.valueOf(customer.getCustomerId()));
        row(form, "Name", customer.getName());
        row(form, "Date of Birth", String.valueOf(customer.getDateOfBirth()));
        row(form, "Mobile", customer.getMobile());
        row(form, "Address", customer.getAddress());
        row(form, "KYC Details", customer.getKycDetails());

        section(form, "LOAN DETAILS");
        row(form, "Loan Product", application.getProduct().name());
        row(form, "Requested Amount", CurrencyFormatter.formatInr(application.getRequestedAmount()));
        row(form, "Approved Amount", CurrencyFormatter.formatInr(application.getApprovedAmount()));
        row(form, "Tenure", application.getTenureMonths() + " months");
        row(form, "Annual Interest Rate", CurrencyFormatter.formatPercent(application.getAnnualInterestRate()));
        row(form, "Monthly EMI", CurrencyFormatter.formatInr(application.getProposedEmi()));
        row(form, "Monthly Net Income", CurrencyFormatter.formatInr(application.getMonthlyIncome()));
        row(form, "Existing Obligations", CurrencyFormatter.formatInr(application.getExistingMonthlyObligations()));
        row(form, "FOIR", CurrencyFormatter.formatPercent(application.getFoirPercentage()));

        appendApprovalDetails(form, application);
        form.append(LINE).append('\n');
        form.append("This is a system-generated document for a simulated loan.\n");
        return form.toString();
    }

    private static void appendApprovalDetails(StringBuilder form, LoanApplication application) {
        section(form, "APPROVAL DETAILS");
        row(form, "Submitted On", format(application.getSubmittedAt()));
        row(form, "Reviewed By", application.getReviewerCode());
        row(form, "Reviewed On", format(application.getDecidedAt()));
        row(form, "Credit Approved By", application.getCreditDecidedBy());
        row(form, "Approval Date", format(application.getCreditDecidedAt()));
        row(form, "Remarks", application.getCreditDecisionReason());
    }

    private static void section(StringBuilder form, String title) {
        form.append(THIN_LINE).append('\n').append(title).append('\n').append(THIN_LINE).append('\n');
    }

    private static void row(StringBuilder form, String label, String value) {
        form.append(String.format("%-22s : %s%n", label, value == null ? "-" : value));
    }

    private static String format(LocalDateTime dateTime) {
        return dateTime == null ? "-" : dateTime.format(DATE_TIME);
    }
}

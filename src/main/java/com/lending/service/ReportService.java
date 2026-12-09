package com.lending.service;

import com.lending.dao.ReportDao;
import com.lending.model.ApplicationStatus;
import com.lending.model.LoanProduct;
import com.lending.model.ReportTable;
import com.lending.util.AppConfig;
import com.lending.util.BusinessDateUtil;
import com.lending.util.DatabaseUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;

/** Prepares the parameters for the six SQL reports and runs them. */
public class ReportService {

    /** The four ways the disbursement report can be grouped, with the matching query in reports.sql. */
    public enum DisbursementGrouping {
        DAILY("report3_disbursement_daily", "Daily"),
        MONTHLY("report3_disbursement_monthly", "Monthly"),
        QUARTERLY("report3_disbursement_quarterly", "Quarterly"),
        BRANCH("report3_disbursement_branch", "Branch-wise");

        private final String queryName;
        private final String label;

        DisbursementGrouping(String queryName, String label) {
            this.queryName = queryName;
            this.label = label;
        }
    }

    private final ReportDao reportDao = new ReportDao();

    /** Report 1. A null product or status means "all". */
    public ReportTable applicationRegister(LoanProduct product, ApplicationStatus status) throws SQLException {
        String productName = product == null ? null : product.name();
        String statusName = status == null ? null : status.name();
        String title = "Application Register (Product: " + (productName == null ? "ALL" : productName)
                + ", Status: " + (statusName == null ? "ALL" : statusName) + ")";
        return run("report1_application_register", title, productName, productName, statusName, statusName);
    }

    /** Report 2, part 1. */
    public ReportTable pipelineByProductAndStatus() throws SQLException {
        return run("report2a_pipeline_by_product_status", "Product Pipeline - by Product and Status");
    }

    /** Report 2, part 2. */
    public ReportTable pipelineByBranchAndProduct() throws SQLException {
        return run("report2b_pipeline_by_branch_product", "Product Pipeline - by Branch and Product");
    }

    /**
     * Report 3. The end date is inclusive: the query uses disbursed_at < (end + 1 day),
     * so a disbursement at 23:59:59 on the end date is counted.
     */
    public ReportTable disbursements(LocalDate startDate, LocalDate endDate, DisbursementGrouping grouping)
            throws BusinessException, SQLException {
        if (startDate.isAfter(endDate)) {
            throw new BusinessException("Start date must not be after end date.");
        }
        String title = grouping.label + " Disbursements from " + startDate + " to " + endDate;
        return run(grouping.queryName, title, startDate, endDate.plusDays(1));
    }

    /** Report 4, measured against the configured business date. */
    public ReportTable overdueReviews() throws SQLException {
        LocalDate businessDate = BusinessDateUtil.today();
        int overdueDays = AppConfig.getInt("utility.review.overdue.days");
        String title = "Overdue Reviews (UNDER_REVIEW for more than " + overdueDays
                + " calendar days, as of " + businessDate + ")";
        return run("report4_overdue_reviews", title, businessDate, businessDate, overdueDays);
    }

    /** Report 5. */
    public ReportTable customersWithoutDisbursement() throws SQLException {
        return run("report5_customers_without_disbursement", "Customers Without Any Disbursement");
    }

    /** Report 6. */
    public ReportTable repeatApplicants() throws SQLException {
        return run("report6_repeat_applicants", "Repeat Applicants (more than one application)");
    }

    private ReportTable run(String queryName, String title, Object... parameters) throws SQLException {
        try (Connection connection = DatabaseUtil.getConnection()) {
            return reportDao.run(connection, queryName, title, parameters);
        }
    }
}

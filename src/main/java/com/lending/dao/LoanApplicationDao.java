package com.lending.dao;

import com.lending.model.ApplicationStatus;
import com.lending.model.LoanApplication;
import com.lending.model.LoanProduct;
import com.lending.model.PendingReview;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** SQL for the loan_applications table. */
public class LoanApplicationDao {

    private static final String SELECT_ALL = "SELECT application_id, application_number, customer_id, product, "
            + "branch_code, branch_name, requested_amount, tenure_months, monthly_income, "
            + "existing_monthly_obligations, annual_interest_rate, proposed_emi, foir_percentage, eligible, "
            + "eligibility_reasons, status, created_by, created_at, submitted_at, decided_at, reviewer_code, "
            + "decision_reason, approved_amount, credit_decided_at, credit_decided_by, credit_decision_reason, "
            + "application_form_path FROM loan_applications ";

    public long insertDraft(Connection connection, LoanApplication application) throws SQLException {
        String sql = "INSERT INTO loan_applications (application_number, customer_id, product, branch_code, "
                + "branch_name, requested_amount, tenure_months, monthly_income, existing_monthly_obligations, "
                + "status, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, application.getApplicationNumber());
            statement.setLong(2, application.getCustomerId());
            statement.setString(3, application.getProduct().name());
            statement.setString(4, application.getBranchCode());
            statement.setString(5, application.getBranchName());
            statement.setObject(6, application.getRequestedAmount());
            statement.setObject(7, application.getTenureMonths());
            statement.setObject(8, application.getMonthlyIncome());
            statement.setObject(9, application.getExistingMonthlyObligations());
            statement.setString(10, ApplicationStatus.DRAFT.name());
            statement.setString(11, application.getCreatedBy());
            statement.setObject(12, application.getCreatedAt());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    /** Updates the editable fields. The WHERE status = 'DRAFT' makes editing impossible after submission. */
    public int updateDraftDetails(Connection connection, LoanApplication application) throws SQLException {
        String sql = "UPDATE loan_applications SET branch_code = ?, branch_name = ?, requested_amount = ?, "
                + "tenure_months = ?, monthly_income = ?, existing_monthly_obligations = ? "
                + "WHERE application_id = ? AND status = 'DRAFT'";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, application.getBranchCode());
            statement.setString(2, application.getBranchName());
            statement.setObject(3, application.getRequestedAmount());
            statement.setObject(4, application.getTenureMonths());
            statement.setObject(5, application.getMonthlyIncome());
            statement.setObject(6, application.getExistingMonthlyObligations());
            statement.setLong(7, application.getApplicationId());
            return statement.executeUpdate();
        }
    }

    public LoanApplication findById(Connection connection, long applicationId) throws SQLException {
        return findOne(connection, SELECT_ALL + "WHERE application_id = ?", applicationId);
    }

    public LoanApplication findByNumber(Connection connection, String applicationNumber) throws SQLException {
        return findOne(connection, SELECT_ALL + "WHERE application_number = ?", applicationNumber);
    }

    /**
     * Reads the application and locks its row until commit/rollback (SELECT ... FOR UPDATE).
     * Any other transaction that wants to change the same application waits, so two
     * decisions (or two disbursements) can never run on the same application at once.
     */
    public LoanApplication findByNumberForUpdate(Connection connection, String applicationNumber) throws SQLException {
        return findOne(connection, SELECT_ALL + "WHERE application_number = ? FOR UPDATE", applicationNumber);
    }

    public LoanApplication findByIdForUpdate(Connection connection, long applicationId) throws SQLException {
        return findOne(connection, SELECT_ALL + "WHERE application_id = ? FOR UPDATE", applicationId);
    }

    public List<LoanApplication> findByCustomer(Connection connection, long customerId) throws SQLException {
        return findMany(connection, SELECT_ALL + "WHERE customer_id = ? ORDER BY application_id", customerId);
    }

    public List<LoanApplication> findByStatus(Connection connection, ApplicationStatus status) throws SQLException {
        return findMany(connection, SELECT_ALL + "WHERE status = ? ORDER BY application_id", status.name());
    }

    /** Counts applications of this product that are still active (block a new application). */
    public int countActiveApplications(Connection connection, long customerId, LoanProduct product) throws SQLException {
        String sql = "SELECT COUNT(*) FROM loan_applications WHERE customer_id = ? AND product = ? "
                + "AND status IN ('DRAFT', 'UNDER_REVIEW', 'CREDIT_APPROVAL', 'APPROVED')";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, customerId);
            statement.setString(2, product.name());
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }

    /** Highest application number starting with the prefix (e.g. "LOAN-20261207-"), or null. */
    public String findLatestApplicationNumber(Connection connection, String prefix) throws SQLException {
        String sql = "SELECT MAX(application_number) FROM loan_applications WHERE application_number LIKE ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, prefix + "%");
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getString(1);
            }
        }
    }

    /** Stores the assessment values that were actually used at submission. */
    public void saveAssessment(Connection connection, LoanApplication application) throws SQLException {
        String sql = "UPDATE loan_applications SET annual_interest_rate = ?, proposed_emi = ?, foir_percentage = ?, "
                + "eligible = ?, eligibility_reasons = ?, submitted_at = ? WHERE application_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBigDecimal(1, application.getAnnualInterestRate());
            statement.setObject(2, application.getProposedEmi());
            statement.setObject(3, application.getFoirPercentage());
            statement.setBoolean(4, Boolean.TRUE.equals(application.getEligible()));
            statement.setString(5, application.getEligibilityReasons());
            statement.setObject(6, application.getSubmittedAt());
            statement.setLong(7, application.getApplicationId());
            statement.executeUpdate();
        }
    }

    /**
     * Conditional status change: only succeeds if the application is still in expectedStatus.
     * Returns false if someone else already moved it, so the caller can roll back.
     */
    public boolean updateStatus(Connection connection, long applicationId,
                                ApplicationStatus expectedStatus, ApplicationStatus newStatus) throws SQLException {
        String sql = "UPDATE loan_applications SET status = ? WHERE application_id = ? AND status = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, newStatus.name());
            statement.setLong(2, applicationId);
            statement.setString(3, expectedStatus.name());
            return statement.executeUpdate() == 1;
        }
    }

    /** Stores reviewer code, decision time and reason (used by reviewer and automatic rejection). */
    public void saveReviewerDecision(Connection connection, LoanApplication application) throws SQLException {
        String sql = "UPDATE loan_applications SET reviewer_code = ?, decided_at = ?, decision_reason = ? "
                + "WHERE application_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, application.getReviewerCode());
            statement.setObject(2, application.getDecidedAt());
            statement.setString(3, application.getDecisionReason());
            statement.setLong(4, application.getApplicationId());
            statement.executeUpdate();
        }
    }

    /** Stores the credit decision (approval or rejection) and, on approval, the approved amount and form path. */
    public void saveCreditDecision(Connection connection, LoanApplication application) throws SQLException {
        String sql = "UPDATE loan_applications SET approved_amount = ?, credit_decided_at = ?, credit_decided_by = ?, "
                + "credit_decision_reason = ?, application_form_path = ? WHERE application_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, application.getApprovedAmount());
            statement.setObject(2, application.getCreditDecidedAt());
            statement.setString(3, application.getCreditDecidedBy());
            statement.setString(4, application.getCreditDecisionReason());
            statement.setString(5, application.getApplicationFormPath());
            statement.setLong(6, application.getApplicationId());
            statement.executeUpdate();
        }
    }

    /** IDs of applications waiting for the core banking push (oldest first). */
    public List<Long> findIdsForCoreBankingPush(Connection connection) throws SQLException {
        String sql = "SELECT application_id FROM loan_applications "
                + "WHERE status IN ('DISBURSED', 'CORE_BANKING_PUSH') ORDER BY application_id";
        List<Long> ids = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                ids.add(resultSet.getLong(1));
            }
        }
        return ids;
    }

    /** All UNDER_REVIEW applications with the customer name, oldest submission first. */
    public List<PendingReview> findPendingReviews(Connection connection) throws SQLException {
        String sql = "SELECT la.application_id, la.application_number, c.name, la.product, la.branch_code, "
                + "la.requested_amount, la.submitted_at FROM loan_applications la "
                + "JOIN customers c ON c.customer_id = la.customer_id "
                + "WHERE la.status = 'UNDER_REVIEW' ORDER BY la.submitted_at, la.application_id";
        List<PendingReview> reviews = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                reviews.add(new PendingReview(
                        resultSet.getLong("application_id"),
                        resultSet.getString("application_number"),
                        resultSet.getString("name"),
                        LoanProduct.valueOf(resultSet.getString("product")),
                        resultSet.getString("branch_code"),
                        resultSet.getBigDecimal("requested_amount"),
                        resultSet.getObject("submitted_at", LocalDateTime.class).toLocalDate()));
            }
        }
        return reviews;
    }

    private LoanApplication findOne(Connection connection, String sql, Object parameter) throws SQLException {
        List<LoanApplication> results = findMany(connection, sql, parameter);
        return results.isEmpty() ? null : results.get(0);
    }

    private List<LoanApplication> findMany(Connection connection, String sql, Object parameter) throws SQLException {
        List<LoanApplication> applications = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, parameter);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    applications.add(mapRow(resultSet));
                }
            }
        }
        return applications;
    }

    private LoanApplication mapRow(ResultSet rs) throws SQLException {
        LoanApplication application = new LoanApplication();
        application.setApplicationId(rs.getLong("application_id"));
        application.setApplicationNumber(rs.getString("application_number"));
        application.setCustomerId(rs.getLong("customer_id"));
        application.setProduct(LoanProduct.valueOf(rs.getString("product")));
        application.setBranchCode(rs.getString("branch_code"));
        application.setBranchName(rs.getString("branch_name"));
        application.setRequestedAmount(rs.getBigDecimal("requested_amount"));
        application.setTenureMonths(rs.getObject("tenure_months", Integer.class));
        application.setMonthlyIncome(rs.getBigDecimal("monthly_income"));
        application.setExistingMonthlyObligations(rs.getBigDecimal("existing_monthly_obligations"));
        application.setAnnualInterestRate(rs.getBigDecimal("annual_interest_rate"));
        application.setProposedEmi(rs.getBigDecimal("proposed_emi"));
        application.setFoirPercentage(rs.getBigDecimal("foir_percentage"));
        application.setEligible(rs.getObject("eligible", Boolean.class));
        application.setEligibilityReasons(rs.getString("eligibility_reasons"));
        application.setStatus(ApplicationStatus.valueOf(rs.getString("status")));
        application.setCreatedBy(rs.getString("created_by"));
        application.setCreatedAt(rs.getObject("created_at", LocalDateTime.class));
        application.setSubmittedAt(rs.getObject("submitted_at", LocalDateTime.class));
        application.setDecidedAt(rs.getObject("decided_at", LocalDateTime.class));
        application.setReviewerCode(rs.getString("reviewer_code"));
        application.setDecisionReason(rs.getString("decision_reason"));
        application.setApprovedAmount(rs.getBigDecimal("approved_amount"));
        application.setCreditDecidedAt(rs.getObject("credit_decided_at", LocalDateTime.class));
        application.setCreditDecidedBy(rs.getString("credit_decided_by"));
        application.setCreditDecisionReason(rs.getString("credit_decision_reason"));
        application.setApplicationFormPath(rs.getString("application_form_path"));
        return application;
    }
}

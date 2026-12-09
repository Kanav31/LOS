package com.lending.service;

import com.lending.dao.CustomerDao;
import com.lending.dao.HistoryDao;
import com.lending.dao.LoanApplicationDao;
import com.lending.model.ApplicationHistory;
import com.lending.model.ApplicationStatus;
import com.lending.model.Customer;
import com.lending.model.EligibilityResult;
import com.lending.model.LoanApplication;
import com.lending.model.LoanProduct;
import com.lending.util.AppConfig;
import com.lending.util.BusinessDateUtil;
import com.lending.util.DatabaseUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/** Create, edit, view and submit loan applications. */
public class LoanApplicationService {

    private static final String NUMBER_PREFIX = "LOAN-";
    private static final String SYSTEM_USER = "SYSTEM";
    private static final int MAX_USER_CODE_LENGTH = 20;

    private final LoanApplicationDao applicationDao = new LoanApplicationDao();
    private final CustomerDao customerDao = new CustomerDao();
    private final HistoryDao historyDao = new HistoryDao();
    private final EligibilityService eligibilityService = new EligibilityService();
    private final WorkflowHelper workflow = new WorkflowHelper();

    /**
     * Creates a DRAFT application.
     * The customer row is locked (SELECT ... FOR UPDATE) before checking for an active
     * application of the same product, so two simultaneous requests for the same customer
     * run one after the other and the second one sees the first one's application.
     */
    public LoanApplication createDraft(LoanApplication draft) throws BusinessException, SQLException {
        validateDraftHeader(draft);
        try (Connection connection = DatabaseUtil.getConnection()) {
            connection.setAutoCommit(false);
            try {
                Customer customer = customerDao.findByIdForUpdate(connection, draft.getCustomerId());
                if (customer == null) {
                    throw new BusinessException("Customer ID " + draft.getCustomerId() + " was not found.");
                }
                if (applicationDao.countActiveApplications(connection, customer.getCustomerId(), draft.getProduct()) > 0) {
                    throw new BusinessException("Customer " + customer.getName() + " already has an active "
                            + draft.getProduct() + " application. A new one is allowed only after it is "
                            + "REJECTED or DISBURSED.");
                }
                LocalDateTime now = BusinessDateUtil.now();
                draft.setApplicationNumber(generateApplicationNumber(connection, now.toLocalDate()));
                draft.setStatus(ApplicationStatus.DRAFT);
                draft.setCreatedAt(now);
                draft.setApplicationId(applicationDao.insertDraft(connection, draft));

                ApplicationHistory created = new ApplicationHistory(draft.getApplicationId(),
                        ApplicationHistory.ACTION_CREATED, null, ApplicationStatus.DRAFT,
                        draft.getCreatedBy(), "Draft application created");
                created.setPerformedAt(now);
                workflow.addHistory(connection, created);

                connection.commit();
                return draft;
            } catch (Exception e) {
                DatabaseUtil.rollback(connection);
                // Two drafts created at the same instant could pick the same number; UNIQUE catches it.
                if (e instanceof SQLException && DatabaseUtil.isDuplicateKeyError((SQLException) e)) {
                    throw new BusinessException("Another application was created at the same moment. "
                            + "Please try again.", e);
                }
                throw e;
            }
        }
    }

    /**
     * Early, friendly check used by the console before the user types all the loan details.
     * It does not lock anything; createDraft repeats the check under a row lock, which is
     * the real guarantee.
     */
    public void checkNoActiveApplication(long customerId, LoanProduct product) throws BusinessException, SQLException {
        try (Connection connection = DatabaseUtil.getConnection()) {
            if (applicationDao.countActiveApplications(connection, customerId, product) > 0) {
                throw new BusinessException("This customer already has an active " + product
                        + " application. A new one is allowed only after it is REJECTED or DISBURSED.");
            }
        }
    }

    /** Updates the financial details of a DRAFT. Any other status is rejected. */
    public LoanApplication editDraft(LoanApplication changes, String userCode) throws BusinessException, SQLException {
        requireUserCode(userCode);
        try (Connection connection = DatabaseUtil.getConnection()) {
            connection.setAutoCommit(false);
            try {
                LoanApplication existing = workflow.lockApplication(connection, changes.getApplicationNumber());
                WorkflowHelper.requireStatus(existing, ApplicationStatus.DRAFT, "edit");
                changes.setApplicationId(existing.getApplicationId());
                applyBranch(changes);
                applicationDao.updateDraftDetails(connection, changes);

                ApplicationHistory edited = new ApplicationHistory(existing.getApplicationId(),
                        ApplicationHistory.ACTION_EDITED, ApplicationStatus.DRAFT, ApplicationStatus.DRAFT,
                        userCode, "Draft details updated");
                edited.setPerformedAt(BusinessDateUtil.now());
                workflow.addHistory(connection, edited);

                connection.commit();
                return applicationDao.findById(connection, existing.getApplicationId());
            } catch (Exception e) {
                DatabaseUtil.rollback(connection);
                throw e;
            }
        }
    }

    /**
     * Submits a DRAFT: runs every eligibility rule, stores the assessment and moves the
     * application to UNDER_REVIEW. If any rule failed it then moves on to REJECTED.
     * The PDF describes the rejection path as DRAFT -> UNDER_REVIEW -> REJECTED, so both
     * steps are recorded in history, inside ONE transaction: either all of it is saved or nothing.
     */
    public EligibilityResult submit(String applicationNumber, String userCode) throws BusinessException, SQLException {
        requireUserCode(userCode);
        try (Connection connection = DatabaseUtil.getConnection()) {
            connection.setAutoCommit(false);
            try {
                LoanApplication application = workflow.lockApplication(connection, applicationNumber);
                WorkflowHelper.requireStatus(application, ApplicationStatus.DRAFT, "submit");
                Customer customer = customerDao.findById(connection, application.getCustomerId());

                LocalDateTime now = BusinessDateUtil.now();
                EligibilityResult result = eligibilityService.assess(customer, application, now.toLocalDate());
                saveAssessment(connection, application, result, now);
                moveToUnderReview(connection, application, userCode, now);
                if (!result.isEligible()) {
                    autoReject(connection, application, result, now);
                }
                connection.commit();
                return result;
            } catch (Exception e) {
                DatabaseUtil.rollback(connection);
                throw e;
            }
        }
    }

    public LoanApplication getByNumber(String applicationNumber) throws BusinessException, SQLException {
        try (Connection connection = DatabaseUtil.getConnection()) {
            LoanApplication application = applicationDao.findByNumber(connection, applicationNumber);
            if (application == null) {
                throw new BusinessException("Application " + applicationNumber + " was not found.");
            }
            return application;
        }
    }

    public List<LoanApplication> listByCustomer(long customerId) throws SQLException {
        try (Connection connection = DatabaseUtil.getConnection()) {
            return applicationDao.findByCustomer(connection, customerId);
        }
    }

    public List<LoanApplication> listByStatus(ApplicationStatus status) throws SQLException {
        try (Connection connection = DatabaseUtil.getConnection()) {
            return applicationDao.findByStatus(connection, status);
        }
    }

    public List<ApplicationHistory> getHistory(String applicationNumber) throws BusinessException, SQLException {
        LoanApplication application = getByNumber(applicationNumber);
        try (Connection connection = DatabaseUtil.getConnection()) {
            return historyDao.findByApplicationId(connection, application.getApplicationId());
        }
    }

    private void saveAssessment(Connection connection, LoanApplication application,
                                EligibilityResult result, LocalDateTime now) throws SQLException {
        application.setAnnualInterestRate(result.getAnnualInterestRate());
        application.setProposedEmi(result.getEmi());
        application.setFoirPercentage(result.getFoirPercentage());
        application.setEligible(result.isEligible());
        application.setEligibilityReasons(result.getReasonsAsText());
        application.setSubmittedAt(now);
        applicationDao.saveAssessment(connection, application);
    }

    private void moveToUnderReview(Connection connection, LoanApplication application, String userCode,
                                   LocalDateTime now) throws BusinessException, SQLException {
        ApplicationHistory submitted = new ApplicationHistory(application.getApplicationId(),
                ApplicationHistory.ACTION_SUBMITTED, ApplicationStatus.DRAFT, ApplicationStatus.UNDER_REVIEW,
                userCode, "Submitted; EMI and FOIR calculated");
        submitted.setPerformedAt(now);
        workflow.changeStatus(connection, submitted);
    }

    private void autoReject(Connection connection, LoanApplication application, EligibilityResult result,
                            LocalDateTime now) throws BusinessException, SQLException {
        application.setReviewerCode(SYSTEM_USER);
        application.setDecidedAt(now);
        application.setDecisionReason("Failed automatic eligibility checks");
        applicationDao.saveReviewerDecision(connection, application);

        ApplicationHistory rejected = new ApplicationHistory(application.getApplicationId(),
                ApplicationHistory.ACTION_AUTO_REJECTED, ApplicationStatus.UNDER_REVIEW, ApplicationStatus.REJECTED,
                SYSTEM_USER, result.getReasonsAsText());
        rejected.setPerformedAt(now);
        workflow.changeStatus(connection, rejected);
    }

    /** LOAN-yyyyMMdd-NNNN, numbered per business date. The UNIQUE constraint is the final guarantee. */
    private String generateApplicationNumber(Connection connection, LocalDate date) throws SQLException {
        String prefix = NUMBER_PREFIX + date.format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
        String latest = applicationDao.findLatestApplicationNumber(connection, prefix);
        int next = latest == null ? 1 : Integer.parseInt(latest.substring(prefix.length())) + 1;
        return prefix + String.format("%04d", next);
    }

    private void validateDraftHeader(LoanApplication draft) throws BusinessException {
        if (draft.getProduct() == null) {
            throw new BusinessException("Loan product must be PERSONAL or EDUCATION.");
        }
        requireUserCode(draft.getCreatedBy());
        applyBranch(draft);
    }

    /** Branch code must be one of the configured branches; the branch name is taken from configuration. */
    private void applyBranch(LoanApplication application) throws BusinessException {
        Map<String, String> branches = AppConfig.getBranches();
        String branchName = branches.get(application.getBranchCode());
        if (branchName == null) {
            throw new BusinessException("Unknown branch code '" + application.getBranchCode()
                    + "'. Valid codes: " + branches.keySet());
        }
        application.setBranchName(branchName);
    }

    /** User / reviewer codes are simple identifiers such as USR01 or REV01 (no login system). */
    static void requireUserCode(String userCode) throws BusinessException {
        if (userCode == null || userCode.isBlank()) {
            throw new BusinessException("User code is required.");
        }
        if (userCode.length() > MAX_USER_CODE_LENGTH) {
            throw new BusinessException("User code must be at most " + MAX_USER_CODE_LENGTH + " characters.");
        }
    }
}

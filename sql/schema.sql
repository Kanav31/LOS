-- =====================================================================
-- Mini Loan Origination - database schema (MySQL 8)
--
-- Run against an EMPTY database, for example:
--   mysql -u root -e "CREATE DATABASE lending_db"
--   mysql -u root lending_db < sql/schema.sql
--
-- This script only creates tables (CREATE TABLE IF NOT EXISTS).
-- It never drops or deletes existing data.
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. customers
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS customers (
    customer_id     BIGINT       NOT NULL AUTO_INCREMENT,
    name            VARCHAR(100) NOT NULL,
    date_of_birth   DATE         NOT NULL,
    mobile          CHAR(10)     NOT NULL,          -- stored as text, never as a number
    address         VARCHAR(255) NOT NULL,          -- needed for NG_CORE_BANKING
    kyc_details     VARCHAR(100) NOT NULL,          -- e.g. "PAN: ABCPS1234K" (fictional)
    created_at      DATETIME     NOT NULL,
    CONSTRAINT pk_customers PRIMARY KEY (customer_id),
    CONSTRAINT uq_customers_mobile UNIQUE (mobile),
    CONSTRAINT chk_customers_mobile CHECK (mobile REGEXP '^[0-9]{10}$')
);

-- ---------------------------------------------------------------------
-- 2. loan_applications
--    Financial inputs are NULL-able while the application is a DRAFT;
--    submission validates that they are present.
--    Assessment fields are filled at submission and never recalculated.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS loan_applications (
    application_id               BIGINT        NOT NULL AUTO_INCREMENT,
    application_number           VARCHAR(30)   NOT NULL,
    customer_id                  BIGINT        NOT NULL,
    product                      VARCHAR(20)   NOT NULL,
    branch_code                  VARCHAR(10)   NOT NULL,
    branch_name                  VARCHAR(100)  NOT NULL,
    requested_amount             DECIMAL(15,2) NULL,
    tenure_months                INT           NULL,
    monthly_income               DECIMAL(15,2) NULL,
    existing_monthly_obligations DECIMAL(15,2) NULL,
    annual_interest_rate         DECIMAL(5,2)  NULL,   -- rate used at submission
    proposed_emi                 DECIMAL(15,2) NULL,
    foir_percentage              DECIMAL(20,4) NULL,
    eligible                     BOOLEAN       NULL,
    eligibility_reasons          VARCHAR(2000) NULL,   -- failed rules, separated by " | "
    status                       VARCHAR(20)   NOT NULL,
    created_by                   VARCHAR(20)   NOT NULL,
    created_at                   DATETIME      NOT NULL,
    submitted_at                 DATETIME      NULL,
    decided_at                   DATETIME      NULL,   -- reviewer decision time
    reviewer_code                VARCHAR(20)   NULL,
    decision_reason              VARCHAR(500)  NULL,
    approved_amount              DECIMAL(15,2) NULL,   -- set at credit approval (= requested amount)
    credit_decided_at            DATETIME      NULL,   -- credit approval or credit rejection time
    credit_decided_by            VARCHAR(20)   NULL,
    credit_decision_reason       VARCHAR(500)  NULL,
    application_form_path        VARCHAR(255)  NULL,
    CONSTRAINT pk_loan_applications PRIMARY KEY (application_id),
    CONSTRAINT uq_loan_applications_number UNIQUE (application_number),
    CONSTRAINT fk_loan_applications_customer FOREIGN KEY (customer_id)
        REFERENCES customers (customer_id),
    CONSTRAINT chk_loan_applications_product CHECK (product IN ('PERSONAL', 'EDUCATION')),
    CONSTRAINT chk_loan_applications_status CHECK (status IN
        ('DRAFT', 'UNDER_REVIEW', 'CREDIT_APPROVAL', 'APPROVED', 'REJECTED',
         'DISBURSED', 'CORE_BANKING_PUSH', 'EXIT')),
    -- Speeds up the "one active application per customer per product" check
    INDEX idx_loan_applications_customer_product (customer_id, product, status),
    INDEX idx_loan_applications_status (status)
);

-- ---------------------------------------------------------------------
-- 3. disbursements
--    UNIQUE(application_id) -> an application can be disbursed only once
--    UNIQUE(reference)      -> references are globally unique
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS disbursements (
    disbursement_id  BIGINT        NOT NULL AUTO_INCREMENT,
    application_id   BIGINT        NOT NULL,
    reference        VARCHAR(30)   NOT NULL,
    amount           DECIMAL(15,2) NOT NULL,
    disbursed_at     DATETIME      NOT NULL,
    disbursed_by     VARCHAR(20)   NOT NULL,
    CONSTRAINT pk_disbursements PRIMARY KEY (disbursement_id),
    CONSTRAINT uq_disbursements_application UNIQUE (application_id),
    CONSTRAINT uq_disbursements_reference UNIQUE (reference),
    CONSTRAINT fk_disbursements_application FOREIGN KEY (application_id)
        REFERENCES loan_applications (application_id),
    CONSTRAINT chk_disbursements_amount CHECK (amount > 0)
);

-- ---------------------------------------------------------------------
-- 4. application_history (audit trail)
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS application_history (
    history_id      BIGINT        NOT NULL AUTO_INCREMENT,
    application_id  BIGINT        NOT NULL,
    action          VARCHAR(40)   NOT NULL,
    old_status      VARCHAR(20)   NULL,      -- NULL for the CREATED action
    new_status      VARCHAR(20)   NOT NULL,
    performed_by    VARCHAR(20)   NOT NULL,
    performed_at    DATETIME      NOT NULL,
    remarks         VARCHAR(2000) NULL,
    CONSTRAINT pk_application_history PRIMARY KEY (history_id),
    CONSTRAINT fk_application_history_application FOREIGN KEY (application_id)
        REFERENCES loan_applications (application_id)
);

-- ---------------------------------------------------------------------
-- 5. system_alerts
--    UNIQUE(application_id, alert_type) -> one REVIEW_OVERDUE alert per
--    application, no matter how many times the utility runs.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS system_alerts (
    alert_id        BIGINT       NOT NULL AUTO_INCREMENT,
    application_id  BIGINT       NOT NULL,
    alert_type      VARCHAR(30)  NOT NULL,
    created_at      DATETIME     NOT NULL,
    CONSTRAINT pk_system_alerts PRIMARY KEY (alert_id),
    CONSTRAINT uq_system_alerts_application_type UNIQUE (application_id, alert_type),
    CONSTRAINT fk_system_alerts_application FOREIGN KEY (application_id)
        REFERENCES loan_applications (application_id)
);

-- ---------------------------------------------------------------------
-- 6. utility_runs (execution log of both background utilities)
--    started_at / completed_at use the real system clock;
--    business_date records which business date the run worked for.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS utility_runs (
    run_id                  BIGINT        NOT NULL AUTO_INCREMENT,
    utility_name            VARCHAR(30)   NOT NULL,   -- OVERDUE_REVIEW or CORE_DATA_PUSH
    triggered_by            VARCHAR(20)   NOT NULL,   -- SCHEDULER or MANUAL
    business_date           DATE          NOT NULL,
    started_at              DATETIME      NOT NULL,
    completed_at            DATETIME      NULL,
    result                  VARCHAR(20)   NOT NULL,   -- RUNNING, SUCCESS, PARTIAL, FAILED
    applications_processed  INT           NOT NULL DEFAULT 0,
    alerts_created          INT           NOT NULL DEFAULT 0,
    output_file             VARCHAR(255)  NULL,
    error_message           VARCHAR(2000) NULL,
    CONSTRAINT pk_utility_runs PRIMARY KEY (run_id)
);

-- ---------------------------------------------------------------------
-- 7. NG_CORE_BANKING (simulated core banking table)
--    UNIQUE(ApplicationID) -> the push can never create duplicates.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS NG_CORE_BANKING (
    CoreBankingID    BIGINT        NOT NULL AUTO_INCREMENT,
    CustomerID       BIGINT        NOT NULL,
    ApplicationID    BIGINT        NOT NULL,
    CustomerName     VARCHAR(100)  NOT NULL,
    Address          VARCHAR(255)  NOT NULL,
    DOB              DATE          NOT NULL,
    KYCDetails       VARCHAR(100)  NOT NULL,
    ApprovedAmount   DECIMAL(15,2) NOT NULL,
    DisbursedAmount  DECIMAL(15,2) NOT NULL,
    DisbursedDate    DATE          NOT NULL,
    PushedAt         DATETIME      NOT NULL,
    CONSTRAINT pk_ng_core_banking PRIMARY KEY (CoreBankingID),
    CONSTRAINT uq_ng_core_banking_application UNIQUE (ApplicationID),
    CONSTRAINT fk_ng_core_banking_customer FOREIGN KEY (CustomerID)
        REFERENCES customers (customer_id),
    CONSTRAINT fk_ng_core_banking_application FOREIGN KEY (ApplicationID)
        REFERENCES loan_applications (application_id)
);

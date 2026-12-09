# ER Diagram

Seven tables: the six logical tables from the assignment plus the simulated `NG_CORE_BANKING` table.
(Paste the Mermaid block into https://mermaid.live or view it on GitHub to see the diagram.)

```mermaid
erDiagram
    customers ||--o{ loan_applications : "applies for"
    loan_applications ||--o| disbursements : "is disbursed by"
    loan_applications ||--o{ application_history : "has audit trail"
    loan_applications ||--o{ system_alerts : "raises"
    loan_applications ||--o| NG_CORE_BANKING : "is pushed to"
    customers ||--o{ NG_CORE_BANKING : "owns"

    customers {
        BIGINT customer_id PK
        VARCHAR name "NOT NULL"
        DATE date_of_birth "NOT NULL"
        CHAR mobile UK "10 digits, CHECK"
        VARCHAR address "NOT NULL"
        VARCHAR kyc_details "NOT NULL"
        DATETIME created_at
    }

    loan_applications {
        BIGINT application_id PK
        VARCHAR application_number UK
        BIGINT customer_id FK
        VARCHAR product "PERSONAL or EDUCATION"
        VARCHAR branch_code
        VARCHAR branch_name
        DECIMAL requested_amount
        INT tenure_months
        DECIMAL monthly_income
        DECIMAL existing_monthly_obligations
        DECIMAL annual_interest_rate
        DECIMAL proposed_emi
        DECIMAL foir_percentage
        BOOLEAN eligible
        VARCHAR eligibility_reasons
        VARCHAR status "8 allowed values"
        VARCHAR created_by
        DATETIME created_at
        DATETIME submitted_at
        DATETIME decided_at
        VARCHAR reviewer_code
        VARCHAR decision_reason
        DECIMAL approved_amount
        DATETIME credit_decided_at
        VARCHAR credit_decided_by
        VARCHAR credit_decision_reason
        VARCHAR application_form_path
    }

    disbursements {
        BIGINT disbursement_id PK
        BIGINT application_id FK,UK
        VARCHAR reference UK
        DECIMAL amount "CHECK > 0"
        DATETIME disbursed_at
        VARCHAR disbursed_by
    }

    application_history {
        BIGINT history_id PK
        BIGINT application_id FK
        VARCHAR action
        VARCHAR old_status
        VARCHAR new_status
        VARCHAR performed_by
        DATETIME performed_at
        VARCHAR remarks
    }

    system_alerts {
        BIGINT alert_id PK
        BIGINT application_id FK
        VARCHAR alert_type
        DATETIME created_at
    }

    utility_runs {
        BIGINT run_id PK
        VARCHAR utility_name
        VARCHAR triggered_by
        DATE business_date
        DATETIME started_at
        DATETIME completed_at
        VARCHAR result
        INT applications_processed
        INT alerts_created
        VARCHAR output_file
        VARCHAR error_message
    }

    NG_CORE_BANKING {
        BIGINT CoreBankingID PK
        BIGINT CustomerID FK
        BIGINT ApplicationID FK,UK
        VARCHAR CustomerName
        VARCHAR Address
        DATE DOB
        VARCHAR KYCDetails
        DECIMAL ApprovedAmount
        DECIMAL DisbursedAmount
        DATE DisbursedDate
        DATETIME PushedAt
    }
```

`system_alerts` also has the composite unique key **UK (application_id, alert_type)**.

## Relationships

| Relationship | Cardinality | How it is enforced |
|---|---|---|
| customers → loan_applications | one-to-many | `loan_applications.customer_id` FK. A customer can have many applications over time, but at most one *active* one per product (checked in the service under a row lock) |
| loan_applications → disbursements | one-to-zero-or-one | FK + `UNIQUE(application_id)`: an application can be disbursed at most once |
| loan_applications → application_history | one-to-many | FK; one row per action/status change |
| loan_applications → system_alerts | one-to-many | FK; `UNIQUE(application_id, alert_type)` allows at most one alert **of each type**, so at most one REVIEW_OVERDUE per application |
| loan_applications → NG_CORE_BANKING | one-to-zero-or-one | FK + `UNIQUE(ApplicationID)`: the push can never create duplicates |
| customers → NG_CORE_BANKING | one-to-many | FK on `CustomerID` |
| utility_runs | independent | an execution log of the two background utilities; no foreign keys |

## Other constraints

| Table | Constraint | Purpose |
|---|---|---|
| customers | `UNIQUE(mobile)`, `CHECK (mobile REGEXP '^[0-9]{10}$')` | mobile unique and exactly 10 digits, even if someone bypasses the app |
| loan_applications | `UNIQUE(application_number)` | application numbers never repeat |
| loan_applications | `CHECK product IN (...)`, `CHECK status IN (...)` | only valid products and statuses can be stored |
| loan_applications | index `(customer_id, product, status)` | fast "active application" check |
| disbursements | `UNIQUE(reference)`, `CHECK (amount > 0)` | globally unique reference; no zero/negative disbursement |

## Data types

* Money: `DECIMAL(15,2)`, never FLOAT/DOUBLE.
* FOIR: `DECIMAL(20,4)` (wide enough even for absurd inputs such as tiny incomes).
* Interest rate: `DECIMAL(5,2)`.
* Mobile: `CHAR(10)` text, so leading zeros are never lost.
* Assessment and decision columns are NULL until the stage that fills them.

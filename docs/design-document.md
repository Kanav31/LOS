# Design Document: Mini Loan Origination Application

## 1. Objective

Build a small lending application that takes a customer from loan application to eligibility
assessment, review, credit approval and simulated disbursement, and then pushes the disbursed loan
to a (simulated) core banking table. The focus is correctness, data integrity and code that is easy
to explain: Core Java, JDBC, SQL and basic OOP only.

## 2. Functional requirements (summary)

| Area | Requirement |
|---|---|
| Customers | Create; search by ID, name, mobile. Name required, DOB not in future, mobile exactly 10 digits and unique |
| Applications | PERSONAL / EDUCATION. Create and edit DRAFT; submit; view details and history; list by customer |
| Eligibility | Age 21-60 on submission, product amount/tenure/income limits (configurable), income > 0, obligations ≥ 0, FOIR ≤ 50%. Show **all** failed rules |
| Duplicates | One active application per customer per product (DRAFT, UNDER_REVIEW, CREDIT_APPROVAL, APPROVED) |
| Review | Reviewer approves (→ CREDIT_APPROVAL) or rejects with a mandatory reason |
| Credit approval | Final approval (→ APPROVED) generates the Application Form; or reject with a reason |
| Disbursement | Only APPROVED; once; full amount; unique reference; atomic |
| Reports | Six SQL reports (`sql/reports.sql`) |
| Utilities | Daily overdue-review alerts + CSV; CoreDataPush to NG_CORE_BANKING → EXIT |
| Business date | Configurable, defaults to today; used everywhere a business date is needed |

## 3. Architecture

A simple layered design. Each layer only calls the layer directly below it.

```
┌──────────────────────────────────────────────────────────────┐
│ console   Menus, keyboard input, printing tables              │  no SQL, no business rules
├──────────────────────────────────────────────────────────────┤
│ service   Business rules, workflow checks, transactions,       │  opens the Connection,
│           the two background utilities                         │  commits / rolls back
├──────────────────────────────────────────────────────────────┤
│ dao       SQL only, PreparedStatement, maps rows to objects    │  uses the Connection it is given
├──────────────────────────────────────────────────────────────┤
│ MySQL     tables + PK/FK/UNIQUE/CHECK constraints              │  final guarantee of integrity
└──────────────────────────────────────────────────────────────┘
  model  - plain data classes and enums, used by every layer
  util   - config, business date, EMI/FOIR, currency, CSV, form file, scheduler
```

### Package responsibilities

| Package | Classes | Responsibility |
|---|---|---|
| `com.lending` | `Main` | Load + validate config, check DB, start scheduler, show menu, stop scheduler |
| `model` | `Customer`, `LoanApplication`, `Disbursement`, `ApplicationHistory`, `CoreBankingRecord`, `UtilityRun`, `PendingReview`, `EligibilityResult`, `ProductRules`, `ReportTable`, enums `ApplicationStatus`, `LoanProduct` | Data only (fields, getters/setters). `ApplicationStatus.isActive()` holds the active rule |
| `dao` | one class per table + `ReportDao` | All SQL. Every method receives a `Connection` so several DAO calls can share one transaction |
| `service` | `CustomerService`, `LoanApplicationService`, `EligibilityService`, `ReviewService`, `DisbursementService`, `ReportService`, `OverdueReviewUtility`, `CoreDataPushUtility`, `UtilityRunRecorder`, `WorkflowHelper`, `BusinessException` | Rules and transactions |
| `console` | `MainMenu` + one menu class per main option, `ConsoleInput`, `ConsolePrinter`, `ApplicationView`, `ApplicationDetails` | User interaction only |
| `util` | `AppConfig`, `BusinessDateUtil`, `DatabaseUtil`, `FinancialCalculator`, `CurrencyFormatter`, `CsvUtil`, `ApplicationFormGenerator`, `UtilityScheduler` | Reusable helpers with no business workflow |

Design choices kept deliberately simple:

* No interfaces for DAOs/services: each has exactly one implementation.
* No framework, no dependency injection: objects are created with `new` in `MainMenu`/`Main`.
* One generic `ReportTable` for all six reports instead of six result classes.
* `BusinessException` (checked) for rule violations: the message is written for the user.

## 4. Loan workflow

```
                 submit (eligible)         reviewer approves         credit approves
   DRAFT ───────────────────────► UNDER_REVIEW ───────────────► CREDIT_APPROVAL ───────────────► APPROVED
     │  submit (ineligible):            │ reviewer rejects            │ credit rejects             │ disburse
     │  DRAFT→UNDER_REVIEW→REJECTED     ▼ (reason required)           ▼ (reason required)          ▼
     └──────────────────────────────► REJECTED ◄──────────────────────┘                         DISBURSED
                                    (terminal)                                                       │ CoreDataPush
                                                                                                     ▼
                                                                         EXIT ◄──── CORE_BANKING_PUSH
```

| From | Action | To | Who |
|---|---|---|---|
| (new) | create draft | DRAFT | user |
| DRAFT | edit | DRAFT | user |
| DRAFT | submit, all rules pass | UNDER_REVIEW | user |
| DRAFT | submit, any rule fails | UNDER_REVIEW → REJECTED (one transaction) | user / SYSTEM |
| UNDER_REVIEW | approve | CREDIT_APPROVAL | reviewer |
| UNDER_REVIEW | reject + reason | REJECTED | reviewer |
| CREDIT_APPROVAL | approve (+ Application Form) | APPROVED | credit officer |
| CREDIT_APPROVAL | reject + reason | REJECTED | credit officer |
| APPROVED | disburse | DISBURSED | operations user |
| DISBURSED | CoreDataPush | CORE_BANKING_PUSH → EXIT (one transaction) | system |

**How transitions are enforced (no state-machine framework):** every operation
1. locks the application row (`SELECT ... FOR UPDATE`),
2. calls `WorkflowHelper.requireStatus(app, REQUIRED_STATUS, "operation")`, which throws
   `BusinessException("Invalid status transition: cannot <operation> application X because it is in status Y ...")`,
3. changes status with a **conditional** update `UPDATE ... SET status = new WHERE id = ? AND status = old`
   and writes the history row in the same transaction (`WorkflowHelper.changeStatus`).

Any transition not in the table above is therefore rejected with a meaningful message.

## 5. Business rules

All product limits come from `application.properties` (`AppConfig.getProductRules`).

| Rule | PERSONAL | EDUCATION |
|---|---|---|
| Amount (inclusive) | 50,000 - 5,00,000 | 1,00,000 - 10,00,000 |
| Tenure in months (inclusive) | 12 - 60 | 12 - 84 |
| Minimum monthly net income | 20,000 | 15,000 |
| Annual interest rate | 12% | 10% |
| Co-borrower | not supported | not allowed |

Common: age 21-60 completed years on the business date (`Period.between`), income > 0, obligations ≥ 0,
tenure a positive whole number, FOIR ≤ 50%, all fields present.

`EligibilityService.assess()` checks **every** rule and collects every failure in a `List<String>`; it never stops at
the first failure. It does not use the database, so every boundary is unit-tested.

## 6. EMI and FOIR

```
EMI  = P × r × (1 + r)^n / ((1 + r)^n − 1)      P = amount, r = annual rate / 12 / 100, n = months
FOIR = (existing obligations + rounded EMI) / monthly income × 100
```

* All money is `BigDecimal`. Intermediate steps use 20 significant digits (`MathContext(20, HALF_UP)`);
  EMI is rounded to 2 decimals with `HALF_UP`.
* 0% interest is handled (`EMI = P / n`) instead of dividing by zero.
* The eligibility decision does **not** use a rounded FOIR: it checks
  `(obligations + EMI) × 100 ≤ 50 × income`, which has no division and so no rounding.
  Example: obligations 6,115.13 give FOIR 50.0000333…% (shown as 50.00%), and it is correctly rejected.
* Worked example: 1,00,000 / 12 months / 12% → EMI 8,884.88; FOIR 46.28% (passes) with obligations 5,000
  and 52.95% (fails) with 7,000.
* The rate, EMI, FOIR, eligibility flag and reasons used at submission are stored on the application, so a later
  configuration change never alters a past assessment.
* Display format: Indian grouping `##,##,###.##` by `CurrencyFormatter` (hand-written because `DecimalFormat`
  supports only one group size).

## 7. Database design

See `er-diagram.md` for the diagram and all constraints. Highlights:

* `disbursements`: `UNIQUE(application_id)` (only one disbursement) and `UNIQUE(reference)` (globally unique).
* `system_alerts`: `UNIQUE(application_id, alert_type)` (one overdue alert per application).
* `NG_CORE_BANKING`: `UNIQUE(ApplicationID)` (no duplicate push).
* `customers`: `UNIQUE(mobile)` plus a `CHECK` for exactly 10 digits.
* `CHECK` constraints on product, status and disbursement amount.
* Product configuration is **not** stored in tables (kept in Java configuration, as the PDF allows).

## 8. Transaction handling

Pattern used by every multi-step operation:

```java
try (Connection connection = DatabaseUtil.getConnection()) {
    connection.setAutoCommit(false);
    try {
        // lock row, validate, several DAO calls using the SAME connection
        connection.commit();
    } catch (Exception e) {
        DatabaseUtil.rollback(connection);
        throw e;
    }
}
```

| Operation | Statements inside one transaction |
|---|---|
| Create draft | lock customer row, count active applications, insert application, insert history |
| Submit | lock application, store assessment, DRAFT→UNDER_REVIEW + history, (if ineligible) decision fields + UNDER_REVIEW→REJECTED + history |
| Reviewer decision | lock, store reviewer code/time/reason, status change + history |
| Credit approval | lock, store approved amount/officer/time, status change + history, write form `.tmp` (commit only if the file was written) |
| Disbursement | lock, check status + no earlier disbursement + reference free, insert disbursement, APPROVED→DISBURSED + history |
| Core push (per application) | lock, DISBURSED→CORE_BANKING_PUSH + history, insert/verify NG_CORE_BANKING, →EXIT + history |

**Concurrency:** `SELECT ... FOR UPDATE` makes a second operation on the same row wait until the first commits;
it then re-reads the new status and is rejected if no longer valid. The UNIQUE constraints are the final safety net:
if two operations ever raced past the Java checks, MySQL would reject the second insert and the transaction would roll back.

**Rollback demonstration:** *Disbursement → Rollback Demo* inserts the disbursement row and then throws before the
status update; the rollback removes the inserted row (verified by an integration test).

## 9. Background utilities

`UtilityScheduler` owns one `ScheduledExecutorService` with two threads.

### Overdue review utility (`OverdueReviewUtility`)

* Scheduled with `scheduleAtFixedRate(task, delayUntilNextRunTime, 24h)`; the run time is `utility.review.time`.
* Menu option *Run Overdue Review Utility Now* calls the **same** `run()` method.
* Steps: find UNDER_REVIEW → days = `ChronoUnit.DAYS.between(submittedDate, businessDate)` →
  overdue if `days > 2` → insert alert if absent → write CSV of **all** pending reviews → log to `utility_runs`.
* Never changes a status. Repeat-safe: an existing alert is skipped; UNIQUE (application_id, alert_type) guarantees it.
* `run()` is `synchronized` so a manual run and a scheduled run cannot overlap.

### CoreDataPush (`CoreDataPushUtility`)

* `scheduleWithFixedDelay(task, 0, 30s)`: runs at startup and 30 s after each run finishes (no busy loop, no overlap).
* Picks up **every** application in DISBURSED (or CORE_BANKING_PUSH), not "new since last run". So nothing
  is missed after a failure, a crash or a restart.
* One transaction per application (see §8). On error: rollback, the application stays DISBURSED, the error is
  recorded in `utility_runs.error_message`, and the next run retries. Other applications are still processed.
* No duplicates: row lock + status re-check, and `UNIQUE(ApplicationID)`. If a row already exists it must match
  (customer, approved amount, disbursed amount, date); otherwise the push fails loudly instead of ignoring it.

### Scheduler safety

* Tasks are wrapped in a `try/catch`: an uncaught exception would silently cancel all future runs of a
  `ScheduledExecutorService` task.
* Threads are daemon threads; `Main` calls `shutdown()` on exit and also registers a JVM shutdown hook
  (for Ctrl+C), waiting up to 10 seconds for a running task to finish.

## 10. Reports

All six queries live in `sql/reports.sql` under marker lines such as `-- [report4_overdue_reviews]`.
`ReportDao` reads that file from the classpath and executes the named query with a `PreparedStatement`, so the file
and the application can never drift apart. Aggregation is done in SQL (JOIN, GROUP BY, HAVING, EXISTS / NOT EXISTS).

| # | Report | Technique |
|---|---|---|
| 1 | Application register, filter by product/status | JOIN; `(? IS NULL OR col = ?)` optional filters |
| 2 | Pipeline by product+status and branch+product | GROUP BY, COUNT, SUM |
| 3 | Disbursements daily / monthly / quarterly / branch | GROUP BY `DATE()`, `DATE_FORMAT`, `QUARTER`; range `>= start AND < end + 1 day` |
| 4 | Overdue reviews | `DATEDIFF(businessDate, DATE(submitted_at)) > 2` |
| 5 | Customers without disbursement | `EXISTS` + `NOT EXISTS`; one row per customer |
| 6 | Repeat applicants | GROUP BY + `HAVING COUNT(*) > 1` |

## 11. Error handling

| Situation | Handling |
|---|---|
| Bad menu choice / number / date | `ConsoleInput` re-prompts; the program never crashes on input |
| Rule violation, invalid transition | `BusinessException` with a user-readable message, printed as `ERROR: ...` |
| Database error | transaction rolled back; printed as `DATABASE ERROR: ...` plus "Nothing was saved" |
| Unique-constraint race | translated into a friendly `BusinessException` (e.g. "reference already used") |
| Missing/invalid configuration | all problems listed at startup, application exits |
| DB unreachable / schema missing | clear message at startup naming the URL and what to check |
| Utility failure | recorded in `utility_runs` (result FAILED/PARTIAL + error message); the scheduler keeps running |
| Input stream closed (Ctrl+D) | clean exit; shutdown hook stops the scheduler |

No `catch` block silently ignores an error: each one rolls back and re-throws, records the error, or prints a warning.

## 12. Testing

* 50 unit tests: EMI/FOIR, all product/age/income boundaries, Indian format, validation, dates, CSV, scheduler maths.
* 33 MySQL integration tests on a separate `lending_test_db`: workflow, transitions, duplicates, disbursement
  integrity, rollback, utilities (repeat runs, failure + retry, restart), all six reports against seed data.
* Details and results: `test-cases.md`.

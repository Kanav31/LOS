# Demonstration Guide

A step-by-step script for the live demo (about 20-25 minutes). Typed values are shown in `code`.
"Main → 2 → 3" means: main menu option 2, then option 3 in that sub-menu.

## 0. Preparation (before the evaluator arrives)

```bash
# Fresh demo database - this DELETES everything in lending_db
mysql -u root -p -e "DROP DATABASE IF EXISTS lending_db; CREATE DATABASE lending_db"
mysql -u root -p lending_db < sql/schema.sql
mysql -u root -p lending_db < sql/seed.sql

mvn clean package                       # shows "Tests run: 83, Failures: 0" (keep this screen for evidence)
rm -rf output                           # start with no generated files

java -Dbusiness.date=2026-10-26 -jar target/mini-loan-origination.jar
```

Say: *"The business date is configurable; I run as of 26 Oct 2026, the date used in the assignment's example."*

**Watch the first screen:** within a second a line appears:
`[CORE_DATA_PUSH | SCHEDULER] ... pushed ... 1`. Seed application LOAN-20261019-0001 was DISBURSED,
and the CoreDataPush utility picked it up on start-up (point 9 below).

## 1. Customer creation (Main → 1)

1. `1` Create: `Neha Kapoor`, `1994-04-12`, `9123456780`, `22 Residency Road, Bengaluru`, `PAN: BBBPK1234Q` → ID 9.
2. `1` again with mobile `9876500001` → **duplicate mobile** error naming customer 1 (Rahul Sharma).
3. Try mobile `98765abc12` → "exactly 10 digits". Try DOB `2030-01-01` → "cannot be in the future".
4. `3` Search by name `sharma`; `4` search by mobile `9123456780`.

## 2. Draft application (Main → 2 → 1)

Customer `9`, product `1` (PERSONAL), branch `3`, amount `100000`, tenure `12`, income `30000`,
obligations `5000`, user `USR01` → **LOAN-20261026-0001** (status DRAFT).
Show *Edit* (option 2) changing nothing / one field, then point out that editing is DRAFT-only.

## 3. Successful eligibility (Main → 2 → 3)

Submit `LOAN-20261026-0001`, user `USR01`:
EMI **INR 8,884.88**, FOIR **46.28%** → ELIGIBLE → UNDER_REVIEW. *"This is the assignment's worked example."*
Option 4 shows the stored assessment. Try option 2 (Edit) on it → **invalid transition** error.

## 4. Failed eligibility with several reasons (Main → 2)

1. `1` Create for customer `9`, product `2` (EDUCATION), branch `1`, amount `40000`, tenure `12`,
   income `19000`, obligations `9000`, user `USR01`.
2. `3` Submit it → **REJECTED** with *every* failed rule listed:
   amount below EDUCATION minimum, FOIR 65.88% above 50%.
3. Main → 8 history of it: `SUBMITTED` (DRAFT→UNDER_REVIEW) then `AUTO_REJECTED` (UNDER_REVIEW→REJECTED).

FOIR boundary (unit tests): obligations `6115.12` → exactly 50% → eligible; `6115.13` → rejected.
Show `FinancialCalculatorTest` / `EligibilityServiceTest` if asked about ages 20/21/60/61 and product limits.

## 5. Reviewer approval (Main → 3)

1. `1` list UNDER_REVIEW (LOAN-20261023-0001, LOAN-20261024-0001, LOAN-20261026-0001).
2. `2` view LOAN-20261026-0001: customer + EMI + FOIR + eligibility.
3. `4` reject `LOAN-20261024-0001` with an **empty reason** → "A rejection reason is required."
4. `3` approve `LOAN-20261026-0001`, reviewer `REV01` → CREDIT_APPROVAL (amount and tenure unchanged).

## 6-7. Credit approval and Application Form (Main → 4)

1. `3` credit approve `LOAN-20261026-0001`, officer `CRD01` → APPROVED and the form path is printed.
2. Open `output/application-forms/LOAN-20261026-0001.txt` and show applicant, loan and approval details.
3. Optional: `4` credit reject `LOAN-20261022-0001` (Ananya) with a reason.

## 8. Simulated disbursement (Main → 5)

1. `2` disburse `LOAN-20261026-0001`, reference *(Enter)*, user `OPS01` → **DISBURSEMENT SUCCESSFUL** box.
2. `2` same application again → "already been disbursed" (**repeated disbursement**).
3. `2` disburse `LOAN-20261020-0001` (Amit, seed APPROVED) with the reference just used
   (e.g. `DISB-20261026-0001`) → "already used" (**duplicate reference**).
4. `2` disburse `LOAN-20261024-0001` (UNDER_REVIEW) → invalid transition.

## 13. Transaction rollback (Main → 5 → 4)

Rollback demo on `LOAN-20261020-0001`, reference `REF-AMIT`, user `OPS01`:
the disbursement row is inserted, then an error is raised. Output: "Transaction ROLLED BACK".
Then `3` view it: still **APPROVED**, no disbursement. Optionally in MySQL:
`SELECT * FROM disbursements WHERE reference='REF-AMIT';` → empty.
Now `2` disburse it with `REF-AMIT` → succeeds (the reference was never stored).

## 9. Core banking push and EXIT (Main → 7)

1. `2` Run Core Banking Push Now → pushed 2 (LOAN-20261026-0001 and LOAN-20261020-0001).
2. `2` again → pushed 0 (**no duplicates**).
3. Main → 8 history of `LOAN-20261026-0001`: DISBURSED → CORE_BANKING_PUSH → EXIT.
4. MySQL: `SELECT * FROM NG_CORE_BANKING;` shows one row per pushed application.

## 11. Overdue review utility (Main → 7)

1. `1` Run Overdue Review Utility Now → 2 pending, **1 new alert** (LOAN-20261023-0001: 3 days;
   LOAN-20261024-0001 is exactly 2 days and is NOT overdue. The empty-reason rejection in step 5 was
   refused, so it is still pending).
2. `1` again → **0 new alerts** (repeat-run safety).
3. Open `output/reports/pending_reviews_20261026.csv` (OverdueFlag Yes/No).
4. `3` View Utility Execution History.
5. Mention: the same `run()` method is scheduled daily at `utility.review.time`.

## 10. The six SQL reports (Main → 6)

`1` (filter PERSONAL / UNDER_REVIEW), `2`, `3` (`2026-09-01` to `2026-10-31`, option `5` = all groupings),
`4`, `5`, `6`. Point to `sql/reports.sql`: the application reads its queries **from that file**.

## 12. Duplicate prevention (Main → 2 → 1)

1. Customer `1` (Rahul), product `2` (EDUCATION) → rejected immediately: he has an active EDUCATION application.
2. Customer `1`, product `1` (PERSONAL) → allowed (his earlier PERSONAL loan reached EXIT).
3. Customer `4` (Sneha) already shows a new PERSONAL DRAFT after her earlier PERSONAL rejection.

## 14. Persistence after restart

1. Main → `0` (scheduler stops: "Background utilities stopped").
2. Start the jar again with the same command.
3. Main → 1 → 4 search `9123456780`; Main → 2 → 5 list customer `9`'s applications: everything is still there.

## Backup: invalid input handling

Type `abc` at any menu, `12.5` for tenure, `31-12-2020` for a date: the program explains and asks again.

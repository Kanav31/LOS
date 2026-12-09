# Assumptions and Interpretation Decisions

The two reference documents are `Assignment_1_Lending.pdf` (the "assignment PDF") and
`Lending_Assignment_Campus_Session.pdf` (the "session deck"). Where they are silent or
disagree, this file records what was implemented and why.

## 1. Workflow stage names

The documents name the stages differently in different places:

| Place | Stage names used |
|---|---|
| Assignment PDF stage table | DRAFT, UNDER_REVIEW, CREDIT APPROVAL, REJECTED, DISBURSEMENT, CORE_BANKING_PUSH, EXIT |
| Assignment PDF "State control" rule | DRAFT → UNDER_REVIEW/REJECTED; UNDER_REVIEW → APPROVED/REJECTED; APPROVED → DISBURSED |
| Session deck | DRAFT → UNDER_REVIEW → CREDIT APPROVAL → DISBURSEMENT → CORE_BANKING_PUSH → EXIT |

**Implemented statuses:** `DRAFT, UNDER_REVIEW, CREDIT_APPROVAL, APPROVED, REJECTED, DISBURSED, CORE_BANKING_PUSH, EXIT`.

* `CREDIT APPROVAL` is stored as `CREDIT_APPROVAL` (no spaces in an enum or status column).
* The stage called "DISBURSEMENT" in the stage table is the status `DISBURSED` (the name used by the
  state-control rule and the disbursement section).

## 2. CREDIT_APPROVAL versus APPROVED

The state-control rule says the reviewer moves UNDER_REVIEW → APPROVED, and the disbursement rule says only
APPROVED can be disbursed. The stage table and the session deck add a separate Credit Approval step
between review and disbursement, where the Application Form is generated.

Interpretation (both rules are kept):

```
UNDER_REVIEW --reviewer approves--> CREDIT_APPROVAL --credit officer approves--> APPROVED --disburse--> DISBURSED
```

* The reviewer's "approve" moves the application to `CREDIT_APPROVAL` (an intermediate stage).
* The credit officer's final approval moves it to `APPROVED` and generates the Application Form.
* Disbursement is allowed only from `APPROVED`, exactly as the integrity rule states.
* Rejection is possible at submission (automatic), at review and at credit approval. `REJECTED` is terminal.

## 3. Automatic rejection path

The PDF describes the failure path as `DRAFT → UNDER_REVIEW → REJECTED`. On a failed submission the
application therefore passes through UNDER_REVIEW: **two** history rows (`SUBMITTED` DRAFT→UNDER_REVIEW and
`AUTO_REJECTED` UNDER_REVIEW→REJECTED) are written in the **same transaction**, so no other user can ever see
the application in UNDER_REVIEW. The reviewer code is stored as `SYSTEM`.

## 4. DISBURSED is terminal for people, not for the system

The rules say DISBURSED is terminal, while the CoreDataPush utility must move disbursed loans on to
CORE_BANKING_PUSH and EXIT. Interpretation: no **manual** menu action is possible on a DISBURSED application;
only the system utility (user code `CORE_PUSH`) moves it forward.

## 5. "Active" applications

The PDF lists DRAFT, UNDER_REVIEW and APPROVED as active. `CREDIT_APPROVAL` lies between UNDER_REVIEW and
APPROVED, so it is **also** treated as active (otherwise a customer could open a second application during
credit approval). REJECTED, DISBURSED, CORE_BANKING_PUSH and EXIT do not block a new application.

The check runs inside a transaction that first locks the customer row (`SELECT ... FOR UPDATE`), so two
simultaneous requests for the same customer cannot both pass it.

## 6. Customer age is checked at submission

"Customer must be at least 21 and no more than 60 completed years old **on submission**." A customer of any
age can therefore be created; the age rule is an eligibility rule evaluated against the business date when
the application is submitted. A future date of birth is rejected at customer creation.

## 7. Additional customer fields

`address` and `kyc_details` were added to the customer table because `NG_CORE_BANKING` requires
Address and KYC Details. KYC is free text (e.g. `PAN: ABCDE1234F`); no real KYC verification is done and all
demo data is fictional.

## 8. "Duplicate mobile with an active application"

The session deck says a duplicate mobile "with an active application must be rejected/handled explicitly".
Mobile numbers are unique per customer (UNIQUE constraint), so a duplicate mobile is **always** rejected at
customer creation. The message names the existing customer ID so the user can search and reuse that customer.

## 9. Draft completeness

A draft may be saved with the financial fields empty (they can be filled later with Edit). Submission
validates that all of them are present. Amount and tenure inputs accept zero/negative numbers at draft time on
purpose, so submission can show the matching rule ("tenure must be a positive whole number", etc.).
Tenure is always a whole number: the console does not accept decimals for it.

## 10. Branches

The PDF adds `Branch_Code` and `Branch_Name` to the application but no branch table. Branches are configured in
`application.properties` (`branches=BR001:New Delhi Main,...`); the user picks one from a list and the name is
taken from configuration, which keeps report grouping consistent. Branch rules are not part of eligibility.

## 11. Approved amount

"Approval must retain the requested amount and tenure" and "disburse ... the full approved amount".
At credit approval `approved_amount` is set equal to `requested_amount`; there is no partial approval and no
partial disbursement.

## 12. Application Form

Generated after credit approval as a formatted **text** file `output/application-forms/<application number>.txt`
(the documents do not require PDF). It is written to a `.tmp` file before the commit and renamed after the commit.
If the database commit fails, the temp file is deleted. If the rename fails after a successful commit, the user is
told, and *Credit Approval → Regenerate Application Form* recreates it. A database rollback cannot undo a file,
which is why the final name is only given after the commit.

## 13. Disbursement reference

The user may type a reference or leave it blank to get `DISB-yyyyMMdd-NNNN`. References are stored in
upper case, so `ref-1` and `REF-1` are the same reference. Uniqueness is enforced by a UNIQUE constraint.

## 14. Overdue alert uniqueness

The utility description says "save a REVIEW_OVERDUE alert **for the day**", but the rule table says "Create **one**
persistent REVIEW_OVERDUE alert **per application**, without duplicates", and the table definition has
UNIQUE (application_id, alert_type). The one-alert-per-application interpretation is implemented: repeated runs on
the same or later days never create a second alert for the same application.

"Overdue" means **more than 2 calendar days** from the submission date, using dates only (not 48 hours):
submitted 24 Oct, business date 26 Oct = 2 days = not overdue; submitted 23 Oct = 3 days = overdue.

## 15. CSV export

The file is named with the **business** date (`pending_reviews_20261026.csv`) and is overwritten if the utility runs
again for the same business date, so it always shows the latest picture. It contains **all** pending reviews with
`OverdueFlag` Yes/No. Amounts use the required Indian format and are therefore quoted (`"1,00,000.00"`).

## 16. Timestamps

* Business timestamps (created, submitted, decided, disbursed, history) = configured business date + real time.
* Utility run `started_at` / `completed_at` = real system clock (when the job actually ran), plus a separate
  `business_date` column. The daily schedule also follows the real clock.

## 17. CoreDataPush

* "Continuously running" is implemented as polling with `scheduleWithFixedDelay` every 30 seconds
  (configurable), starting immediately at application start. No busy loop.
* Each application is pushed in its own transaction: DISBURSED → CORE_BANKING_PUSH → EXIT plus the
  NG_CORE_BANKING insert and both history rows. On any error everything rolls back and the application stays
  DISBURSED, so it is retried by the next run (including after a restart).
* If NG_CORE_BANKING already has a row for the application, it is accepted only if customer, amounts and
  disbursed date match; otherwise the push fails and is left for investigation.
* Scheduled runs that find nothing to do are not written to `utility_runs` (that would add a row every 30 seconds).
  Manual runs are always recorded.

## 18. Rollback demonstration

The required "controlled transaction failure" is shown with *Loan Disbursement → Rollback Demo*. It inserts the
disbursement row and then deliberately raises an error before the status update. The whole transaction rolls
back, which the integration test `DisbursementIntegrationTest.shouldRollBackEverythingWhenDisbursementFailsHalfWay`
also verifies. This is a clearly labelled demo option; the normal disbursement path never fails on purpose.

## 19. Console user interface

The assignment requires a menu-driven console application; a web UI/REST API is optional and was not built.

## 20. Marking rubric differences

The two documents give different rubrics:

| Area | Assignment PDF | Session deck |
|---|---|---|
| Functional workflow and validations | 25 | 20 |
| Java design and implementation | 20 | 20 |
| Database schema and six SQL reports | 20 | 15 |
| Financial calculations and transactional integrity | 15 | 10 |
| Background utility and repeat-run safety | 5 | 5 |
| Verification evidence and documentation | 10 | 10 |
| Demonstration and explanation | 5 (PowerPoint) | 10 |
| UI representation | - | 10 |

The deck's note also says "UI representation ... now carries its own 5 marks" while its table shows 10.
No implementation choice depends on this; the work aims to satisfy both.

## 21. Other decisions

* Application number: `LOAN-<business date yyyyMMdd>-<4-digit sequence>`, unique by DB constraint.
* User/reviewer codes are free-text identifiers (max 20 characters); no authentication.
* Product rules are read from configuration at submission time and the values used (interest rate, EMI, FOIR,
  reasons) are stored on the application, so later configuration changes never alter past assessments.
* FOIR is compared with the limit **without rounding** (`(obligations + EMI) × 100 ≤ 50 × income`); it is stored
  with 4 decimals and displayed with 2.

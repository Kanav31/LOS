# Test Case Document

**Environment:** macOS (arm64), OpenJDK 17.0.21, Maven 3.10.2, MySQL 8.0.46 (local).
**Executed on:** 2026-12-08. Business date for tests: **2026-10-26** (fixed in `src/test/resources/application.properties`).

**How results were obtained**

* **Automated:** `mvn clean package` ran 83 JUnit tests: **83 passed, 0 failed, 0 skipped**.
  The "Evidence" column names the test class and method.
  Integration tests ran against a real MySQL database (`lending_test_db`).
* **Console:** the packaged jar was run against `lending_db` with the seed data and
  `-Dbusiness.date=2026-10-26`, using scripted keyboard input. The output was checked by reading it.

Status values: **Pass** = executed and the actual result matched the expected result.

## 1. Customer validation

| ID | Scenario | Input | Expected Result | Actual Result | Status | Evidence |
|---|---|---|---|---|---|---|
| TC-C01 | Valid customer | Name, DOB 1990-05-14, mobile 9876543210, address, KYC | Saved, ID returned | Saved; found again by ID, mobile and name | Pass | `CustomerValidationTest.shouldAcceptValidCustomer`, `LoanWorkflowIntegrationTest.shouldCreateCustomerAndFindItAgain`, console (Neha Kapoor → ID 9) |
| TC-C02 | Duplicate mobile | Mobile of an existing customer | Rejected; message names existing customer ID | "Mobile number 9876500001 is already registered to customer ID 1 (Rahul Sharma). Search by mobile to reuse this customer." | Pass | `shouldRejectDuplicateMobileAndPointToExistingCustomer`, console |
| TC-C03 | Mobile with 9 digits | 987654321 | Rejected | "Mobile number must contain exactly 10 digits" | Pass | `shouldRejectMobileWithFewerThanTenDigits` |
| TC-C04 | Mobile with 11 digits | 98765432101 | Rejected | Rejected | Pass | `shouldRejectMobileWithMoreThanTenDigits` |
| TC-C05 | Mobile with letters | 98765abcde | Rejected | Rejected | Pass | `shouldRejectMobileContainingLetters` |
| TC-C06 | Future date of birth | Business date + 1 day | Rejected | "Date of birth cannot be in the future" | Pass | `shouldRejectFutureDateOfBirth` |
| TC-C07 | Empty name | "   " | Rejected | "Name must not be empty" | Pass | `shouldRejectEmptyName` |
| TC-C08 | Several invalid fields | empty name, null DOB, mobile "12", empty address/KYC | All 5 problems reported together | 5 messages | Pass | `shouldReportAllProblemsAtOnce` |
| TC-C09 | Age 20 at submission | DOB 2005-10-27 (turns 21 on 27 Oct) | Not eligible | "Customer age 20 is below the minimum age of 21 years." | Pass | `EligibilityServiceTest.shouldRejectAge20`, `LoanWorkflowIntegrationTest.shouldStoreEveryFailedReasonOnSubmission` |
| TC-C10 | Age 21 (birthday) | DOB 2005-10-26 | Eligible | Eligible | Pass | `shouldAcceptAge21OnBirthday` |
| TC-C11 | Age 60 | DOB 1965-10-27 (turns 61 tomorrow) | Eligible | Eligible | Pass | `shouldAcceptAge60UntilTheDayBefore61stBirthday` |
| TC-C12 | Age 61 | DOB 1965-10-26 | Not eligible | "Customer age 61 is above the maximum age of 60 years." | Pass | `shouldRejectAge61` |
| TC-C13 | Search by name / mobile | "sharma"; 9123456780 | Matching customers shown | Rahul Sharma listed; Neha Kapoor found by mobile after restart | Pass | console sessions 1 and 3 |

## 2. Product validation (other inputs kept valid so only one rule is tested)

| ID | Scenario | Input | Expected Result | Actual Result | Status | Evidence |
|---|---|---|---|---|---|---|
| TC-P01 | PERSONAL min and max amount | 50,000 and 5,00,000 | Eligible | Eligible | Pass | `shouldAcceptPersonalAmountBoundaries` |
| TC-P02 | PERSONAL amount below/above | 49,999.99 and 5,00,000.01 | One failure each | "below the PERSONAL minimum" / "above the PERSONAL maximum" | Pass | `shouldRejectPersonalAmountOutsideBoundaries` |
| TC-P03 | PERSONAL tenure | 12, 60 pass; 11, 61 fail | As stated | As stated | Pass | `shouldApplyPersonalTenureBoundaries` |
| TC-P04 | EDUCATION amount | 1,00,000 and 10,00,000 pass; 99,999.99 and 10,00,000.01 fail | As stated | As stated | Pass | `shouldApplyEducationAmountBoundaries` |
| TC-P05 | EDUCATION tenure | 12, 84 pass; 11, 85 fail | As stated | As stated | Pass | `shouldApplyEducationTenureBoundaries` |
| TC-P06 | PERSONAL min income | 20,000 pass; 19,999.99 fail | As stated | As stated | Pass | `shouldApplyPersonalMinimumIncome` |
| TC-P07 | EDUCATION min income | 15,000 pass; 14,999.99 fail | As stated | As stated | Pass | `shouldApplyEducationMinimumIncome` |
| TC-P08 | Negative income | -1 | Not eligible; FOIR not calculated | "Monthly net income must be positive."; FOIR null | Pass | `shouldRejectNegativeIncomeWithoutCalculatingFoir` |
| TC-P09 | Negative obligations | -0.01 | Not eligible | "Existing monthly obligations cannot be negative." | Pass | `shouldRejectNegativeObligations` |
| TC-P10 | Invalid tenure | 0 | Not eligible; EMI not calculated | "Tenure must be a positive whole number of months." | Pass | `shouldRejectZeroOrNegativeTenure` |
| TC-P11 | Zero amount | 0 | Not eligible | "Requested amount must be positive." | Pass | `shouldRejectZeroAmount` |
| TC-P12 | Missing required fields | product only | 4 "required" reasons | 4 reasons, EMI null | Pass | `shouldReportEveryMissingRequiredField` |
| TC-P13 | Non-numeric input in console | "abc" for menu, ",,," for amount | Re-prompt, no crash | "Invalid choice" / "Please enter a number" | Pass | console session 1 |

## 3. Financial calculations

| ID | Scenario | Input | Expected Result | Actual Result | Status | Evidence |
|---|---|---|---|---|---|---|
| TC-F01 | Worked EMI example | 1,00,000, 12 months, 12% | 8884.88 | 8884.88 | Pass | `FinancialCalculatorTest.shouldCalculateEmiOf8884_88ForWorkedExample`, console |
| TC-F02 | FOIR passes | obligations 5,000, income 30,000 | ≈46.28%, eligible | 46.28% (stored 46.2829), UNDER_REVIEW | Pass | `shouldGiveFoirOf46_28AndPassWhenObligationsAre5000`, `shouldMoveEligibleApplicationToUnderReviewAndStoreAssessment`, console |
| TC-F03 | FOIR fails | obligations 7,000 | ≈52.95%, not eligible | 52.95%, REJECTED | Pass | `shouldGiveFoirOf52_95AndFailWhenObligationsAre7000`, `shouldAutoRejectIneligibleApplicationThroughUnderReview` |
| TC-F04 | FOIR exactly 50% | obligations 6,115.12 | Eligible | Eligible | Pass | `shouldPassWhenFoirIsExactly50Percent`, `shouldAcceptFoirOfExactly50AndRejectOnePaisaMore` |
| TC-F05 | FOIR one paisa above 50% | obligations 6,115.13 (50.00003%) | Not eligible (even though it displays as 50.00%) | Not eligible | Pass | `shouldFailWhenFoirIsOnePaisaAbove50Percent` |
| TC-F06 | 0% interest | 1,20,000, 12 months, 0% | 10000.00 (no divide by zero) | 10000.00 | Pass | `shouldDividePrincipalByTenureWhenInterestRateIsZero` |
| TC-F07 | EDUCATION EMI | 1,00,000, 84 months, 10% | 1660.12 | 1660.12 | Pass | `shouldCalculateEducationEmiAtTenPercent` |
| TC-F08 | Indian currency format | 50000; 100000; 1000000; 12345678.5 | 50,000.00; 1,00,000.00; 10,00,000.00; 1,23,45,678.50 | Same | Pass | `CurrencyFormatterTest.shouldUseIndianDigitGrouping` |
| TC-F09 | Format edge cases | 999; 1.005; -100000; null | 999.00; 1.01; -1,00,000.00; "-" | Same | Pass | `CurrencyFormatterTest` (other methods) |

## 4. Duplicate applications

| ID | Scenario | Input | Expected Result | Actual Result | Status | Evidence |
|---|---|---|---|---|---|---|
| TC-D01 | Second active, same product | PERSONAL DRAFT exists, create PERSONAL | Rejected | "already has an active PERSONAL application" | Pass | `shouldBlockSecondActiveApplicationForSameProductOnly`, console |
| TC-D02 | Different product | PERSONAL active, create EDUCATION | Allowed | Allowed | Pass | same test; console (Neha EDUCATION) |
| TC-D03 | After rejection | PERSONAL REJECTED, create PERSONAL | Allowed | Allowed | Pass | `shouldAllowNewApplicationAfterRejection` |
| TC-D04 | After disbursement | PERSONAL DISBURSED, create PERSONAL | Allowed | Allowed | Pass | `DisbursementIntegrationTest.shouldAllowNewApplicationAfterDisbursement` |
| TC-D05 | During CREDIT_APPROVAL | PERSONAL in CREDIT_APPROVAL | Rejected | Rejected | Pass | `shouldBlockNewApplicationWhileInCreditApproval` |
| TC-D06 | Seed: Rahul EDUCATION UNDER_REVIEW | create EDUCATION for customer 1 | Rejected before details are typed | Rejected right after product choice | Pass | console session 2 |

## 5. Workflow

| ID | Scenario | Input | Expected Result | Actual Result | Status | Evidence |
|---|---|---|---|---|---|---|
| TC-W01 | Successful submission | Worked example, obligations 5,000 | UNDER_REVIEW; EMI/FOIR/rate/submitted_at stored | As expected | Pass | `shouldMoveEligibleApplicationToUnderReviewAndStoreAssessment` |
| TC-W02 | Automatic rejection | obligations 7,000 | DRAFT→UNDER_REVIEW→REJECTED, 2 history rows in 1 transaction | CREATED, SUBMITTED, AUTO_REJECTED | Pass | `shouldAutoRejectIneligibleApplicationThroughUnderReview` |
| TC-W03 | Multiple failure reasons | age 20 + FOIR; or age + income + FOIR | All reasons shown and stored | 2 (DB) / 3 (unit) reasons; console listed "1. amount below EDUCATION minimum 2. FOIR 65.88% exceeds" | Pass | `shouldStoreEveryFailedReasonOnSubmission`, `shouldReportEveryFailedRuleTogether`, console |
| TC-W04 | Edit DRAFT | amount 1,50,000 | Updated | Updated | Pass | `shouldAllowEditOnlyInDraft` |
| TC-W05 | Edit non-DRAFT | edit after submission | Rejected | "Invalid status transition: cannot edit ..." | Pass | `shouldAllowEditOnlyInDraft` |
| TC-W06 | Reviewer approval | REV01 | CREDIT_APPROVAL; amount and tenure unchanged | As expected | Pass | `shouldRunReviewerAndCreditApprovalAndGenerateForm`, console |
| TC-W07 | Reviewer rejection | reason "Incomplete documents" | REJECTED, reason stored | As expected | Pass | `shouldRejectByReviewerWithReason` |
| TC-W08 | Missing rejection reason | blank reason (reviewer and credit) | Rejected, status unchanged | "A rejection reason is required." | Pass | `shouldRequireReasonForReviewerAndCreditRejection`, console |
| TC-W09 | Credit approval | CRD01 | APPROVED; approved amount = requested | As expected | Pass | `shouldRunReviewerAndCreditApprovalAndGenerateForm`, console |
| TC-W10 | Credit rejection | reason given | REJECTED, reason stored | As expected | Pass | `shouldRequireReasonForReviewerAndCreditRejection` |
| TC-W11 | Application Form | after credit approval | `output/application-forms/<no>.txt` with applicant, loan and approval details; no `.tmp` left | File contains number, name, KYC, 1,00,000.00, 8,884.88, CRD01 | Pass | same test; console (file inspected) |
| TC-W12 | Invalid transitions | review/credit-approve a DRAFT; resubmit UNDER_REVIEW; credit-approve UNDER_REVIEW; approve/submit REJECTED | All rejected, status unchanged | All rejected | Pass | `shouldRejectInvalidStatusTransitions` |
| TC-W13 | Application history | view history after full flow | Every step with old/new status, user, time, remarks | 7 rows CREATED → CORE_BANKING_PUSH_COMPLETED | Pass | console session 2 |

## 6. Disbursement

| ID | Scenario | Input | Expected Result | Actual Result | Status | Evidence |
|---|---|---|---|---|---|---|
| TC-B01 | Successful disbursement | APPROVED app, blank reference | DISBURSED, full amount, ref DISB-yyyyMMdd-NNNN, confirmation | As expected | Pass | `shouldDisburseFullApprovedAmountOnce`, console |
| TC-B02 | Repeated disbursement | same app again | Rejected | "has already been disbursed (reference ...)" | Pass | `shouldRejectRepeatedDisbursement`, console |
| TC-B03 | Duplicate reference | reference used by another application | Rejected | "... is already used. References must be globally unique." | Pass | `shouldRejectDuplicateReferenceAcrossApplications`, console |
| TC-B04 | DB constraint without Java checks | direct INSERT of second disbursement | MySQL rejects | SQLException (duplicate key) | Pass | `shouldEnforceUniqueConstraintsInDatabaseItself` |
| TC-B05 | From DRAFT / UNDER_REVIEW / REJECTED | each status | Rejected, nothing inserted | Rejected each time, 0 rows | Pass | `shouldRejectDisbursementFromDraftUnderReviewAndRejected`, console (UNDER_REVIEW) |
| TC-B06 | Controlled failure + full rollback | Rollback Demo (error after insert) | No disbursement row, still APPROVED, no new history | As expected; same reference then used successfully | Pass | `shouldRollBackEverythingWhenDisbursementFailsHalfWay`, console |

## 7. Overdue review utility (business date 2026-10-26)

| ID | Scenario | Input | Expected Result | Actual Result | Status | Evidence |
|---|---|---|---|---|---|---|
| TC-U01 | Waiting exactly 2 days | submitted 24 Oct 23:59 | Not overdue, no alert, OverdueFlag No | As expected | Pass | `shouldAlertOnlyAfterMoreThanTwoDaysAndNeverDuplicate`, `SmallUtilitiesTest.shouldNotBeOverdueAfterExactlyTwoCalendarDays` |
| TC-U02 | Waiting 3 days | submitted 23 Oct 00:01 | Overdue, 1 alert, OverdueFlag Yes | As expected | Pass | same tests |
| TC-U03 | Repeat run | run twice | 2nd run creates 0 alerts; total 1 | As expected (also console: 1 then 0) | Pass | same test, console |
| TC-U04 | CSV content | 2 pending reviews | Both rows, header, Yes/No, quoted Indian amounts, escaped names | Exact lines match | Pass | `shouldExportAllPendingReviewsWithOverdueFlag` |
| TC-U05 | Status unchanged | after runs | Still UNDER_REVIEW | As expected | Pass | `shouldAlertOnlyAfterMoreThanTwoDaysAndNeverDuplicate` |
| TC-U06 | Execution history | after runs | utility_runs rows with SUCCESS, counts | 2 SUCCESS rows; console history table | Pass | same test, console |
| TC-U07 | Daily scheduled trigger | `utility.review.time` = next minute | Runs automatically with trigger SCHEDULER | Ran at the configured minute, logged as SCHEDULER/SUCCESS | Pass | console (app left running ~80 s) |

## 8. CoreDataPush utility

| ID | Scenario | Input | Expected Result | Actual Result | Status | Evidence |
|---|---|---|---|---|---|---|
| TC-K01 | Successful push | 2 disbursed apps | Both EXIT, 2 NG_CORE_BANKING rows, 2 history rows each | As expected | Pass | `shouldPushEveryDisbursedApplicationOnceAndMoveToExit` |
| TC-K02 | Correct data copied | 1 app | Name, address, DOB, KYC, amounts, disbursed date copied | Matches | Pass | `shouldCopyCustomerAndLoanDetailsIntoCoreBanking` |
| TC-K03 | Repeat execution | run again (manual + scheduled) | No new rows | Still 2 rows | Pass | `shouldPushEveryDisbursedApplicationOnceAndMoveToExit` |
| TC-K04 | Failed push, then retry | conflicting NG_CORE_BANKING row for one app | That app rolls back to DISBURSED; other app still pushed (PARTIAL); after fixing, next run pushes it | As expected | Pass | `shouldLeaveFailedPushRecoverableAndRetryLater` |
| TC-K05 | Recovery after restart | new utility instance / new JVM | Pending DISBURSED apps pushed | Seed app 8 pushed at start of session 1; app disbursed in session 1 pushed at start of session 2 | Pass | same test, console |
| TC-K06 | Existing matching core row | matching row already present | Accepted, verified, no duplicate | EXIT, 1 row | Pass | `shouldAcceptMatchingExistingCoreRecordWithoutDuplicating` |

## 9. Persistence

| ID | Scenario | Input | Expected Result | Actual Result | Status | Evidence |
|---|---|---|---|---|---|---|
| TC-S01 | Data survives restart | Create customer + applications, exit, start again | Customer and applications still present with final statuses | Neha Kapoor found; LOAN-20261026-0001 EXIT, -0002 REJECTED | Pass | console sessions 1-3 |

## 10. Reports (seed data, business date 2026-10-26)

| ID | Scenario | Input | Expected Result | Actual Result | Status | Evidence |
|---|---|---|---|---|---|---|
| TC-R01 | Application register filters | all / PERSONAL / UNDER_REVIEW / both | 10 / 7 / 2 / 1 rows | Same | Pass | `reportOneShouldFilterByProductAndStatus`, console |
| TC-R02 | Product pipeline | - | PERSONAL+EXIT 2 apps 4,50,000; BR001+PERSONAL 3 apps 3,80,000 | Same | Pass | `reportTwoShouldGroupByProductStatusAndByBranchProduct` |
| TC-R03 | Disbursement report | 2026-09-01 to 2026-10-31 | daily 3 rows; monthly 2026-10 = 8,00,000; quarters Q3/Q4; 3 branches | Same | Pass | `reportThreeShouldGroupDailyMonthlyQuarterlyAndByBranch` |
| TC-R04 | End date inclusive | 18 Oct to 18 Oct (disbursed 10:00) | 1 row | 1 row | Pass | `reportThreeShouldIncludeWholeEndDate` |
| TC-R05 | Start after end | 31 Oct to 1 Sep | Rejected | BusinessException | Pass | same test |
| TC-R06 | Overdue reviews | - | only LOAN-20261023-0001, 3 days | Same | Pass | `reportFourShouldListOnlyReviewsOlderThanTwoDays`, console |
| TC-R07 | Customers without disbursement | - | customers 2, 3, 4, 6 once each (Kavya excluded: no application) | Same | Pass | `reportFiveShouldListEachCustomerWithoutDisbursementOnce` |
| TC-R08 | Repeat applicants | - | customers 1, 3, 4; Rahul 7,00,000 | Same | Pass | `reportSixShouldListRepeatApplicantsWithTotals` |

## 11. Configuration and startup

| ID | Scenario | Input | Expected Result | Actual Result | Status | Evidence |
|---|---|---|---|---|---|---|
| TC-X01 | Invalid configuration | business.date=26-10-2026, personal.min.amount=abc, utility.review.time=25:99 | All 3 problems listed, app exits | All 3 listed | Pass | console |
| TC-X02 | Wrong DB password | -Ddb.password=wrong | Clear message, app exits | "Cannot use the database ... Access denied ..." | Pass | console |
| TC-X03 | Empty business date | business.date= | Uses today | "Business date: 2026-12-08" (the real date) | Pass | console |
| TC-X04 | Test configuration valid | test properties | No errors | No errors | Pass | `SmallUtilitiesTest.shouldHaveValidTestConfiguration` |

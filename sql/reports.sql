-- =====================================================================
-- Mini Loan Origination - the six required SQL reports
--
-- The Java application loads its queries from THIS file at runtime
-- (see com.lending.dao.ReportDao), so what you read here is exactly what
-- the application executes.
--
-- Format: every query starts with a marker line  -- [query_name]
-- and ends with a semicolon. "?" marks a parameter, bound with a
-- PreparedStatement. To run a query by hand in the mysql client, replace each
-- ? with a value (examples are given above each query).
-- =====================================================================


-- ---------------------------------------------------------------------
-- REPORT 1: Application register
-- Parameters: product, product, status, status
--   Passing NULL for product (or status) means "all products" (or "all statuses").
--   Example: replace the ?s with 'PERSONAL','PERSONAL',NULL,NULL
-- ---------------------------------------------------------------------
-- [report1_application_register]
SELECT la.application_number   AS `Application No`,
       c.name                  AS `Customer`,
       la.product              AS `Product`,
       la.requested_amount     AS `Requested Amount`,
       la.proposed_emi         AS `EMI`,
       la.status               AS `Status`,
       DATE(la.submitted_at)   AS `Submitted On`
FROM loan_applications la
JOIN customers c ON c.customer_id = la.customer_id
WHERE (? IS NULL OR la.product = ?)
  AND (? IS NULL OR la.status = ?)
ORDER BY la.application_id;


-- ---------------------------------------------------------------------
-- REPORT 2a: Product pipeline - count and requested amount by product and status
-- ---------------------------------------------------------------------
-- [report2a_pipeline_by_product_status]
SELECT la.product                           AS `Product`,
       la.status                            AS `Status`,
       COUNT(*)                             AS `Applications`,
       COALESCE(SUM(la.requested_amount), 0) AS `Total Requested`
FROM loan_applications la
GROUP BY la.product, la.status
ORDER BY la.product, la.status;


-- ---------------------------------------------------------------------
-- REPORT 2b: Product pipeline - count and requested amount by branch and product
-- ---------------------------------------------------------------------
-- [report2b_pipeline_by_branch_product]
SELECT la.branch_code                       AS `Branch Code`,
       la.branch_name                       AS `Branch Name`,
       la.product                           AS `Product`,
       COUNT(*)                             AS `Applications`,
       COALESCE(SUM(la.requested_amount), 0) AS `Total Requested`
FROM loan_applications la
GROUP BY la.branch_code, la.branch_name, la.product
ORDER BY la.branch_code, la.product;


-- ---------------------------------------------------------------------
-- REPORT 3: Disbursements for a date range
-- Parameters (all four variants): range start, day AFTER range end
--   "disbursed_at < end + 1 day" includes every disbursement made at any
--   time on the end date (23:59:59 included).
--   Example: '2026-10-01', '2026-11-01' covers 1 Oct to 31 Oct.
-- ---------------------------------------------------------------------
-- [report3_disbursement_daily]
SELECT DATE(d.disbursed_at)   AS `Date`,
       COUNT(*)               AS `Disbursements`,
       SUM(d.amount)          AS `Total Disbursed`
FROM disbursements d
WHERE d.disbursed_at >= ? AND d.disbursed_at < ?
GROUP BY DATE(d.disbursed_at)
ORDER BY DATE(d.disbursed_at);

-- [report3_disbursement_monthly]
SELECT DATE_FORMAT(d.disbursed_at, '%Y-%m') AS `Month`,
       COUNT(*)                             AS `Disbursements`,
       SUM(d.amount)                        AS `Total Disbursed`
FROM disbursements d
WHERE d.disbursed_at >= ? AND d.disbursed_at < ?
GROUP BY DATE_FORMAT(d.disbursed_at, '%Y-%m')
ORDER BY DATE_FORMAT(d.disbursed_at, '%Y-%m');

-- [report3_disbursement_quarterly]
SELECT CONCAT(YEAR(d.disbursed_at), '-Q', QUARTER(d.disbursed_at)) AS `Quarter`,
       COUNT(*)                                                    AS `Disbursements`,
       SUM(d.amount)                                               AS `Total Disbursed`
FROM disbursements d
WHERE d.disbursed_at >= ? AND d.disbursed_at < ?
GROUP BY CONCAT(YEAR(d.disbursed_at), '-Q', QUARTER(d.disbursed_at))
ORDER BY CONCAT(YEAR(d.disbursed_at), '-Q', QUARTER(d.disbursed_at));

-- [report3_disbursement_branch]
SELECT la.branch_code   AS `Branch Code`,
       la.branch_name   AS `Branch Name`,
       COUNT(*)         AS `Disbursements`,
       SUM(d.amount)    AS `Total Disbursed`
FROM disbursements d
JOIN loan_applications la ON la.application_id = d.application_id
WHERE d.disbursed_at >= ? AND d.disbursed_at < ?
GROUP BY la.branch_code, la.branch_name
ORDER BY la.branch_code;


-- ---------------------------------------------------------------------
-- REPORT 4: Overdue reviews
-- Parameters: business date, business date, overdue days (2)
--   "More than 2 calendar days": DATEDIFF ignores the time of day, so
--   submitted 23 Oct, business date 26 Oct -> 3 days -> overdue;
--   submitted 24 Oct -> 2 days -> NOT overdue.
--   Example: '2026-10-26', '2026-10-26', 2
-- ---------------------------------------------------------------------
-- [report4_overdue_reviews]
SELECT la.application_number                 AS `Application No`,
       c.name                                AS `Customer`,
       la.product                            AS `Product`,
       la.requested_amount                   AS `Requested Amount`,
       DATE(la.submitted_at)                 AS `Submitted On`,
       DATEDIFF(?, DATE(la.submitted_at))    AS `Days Waiting`
FROM loan_applications la
JOIN customers c ON c.customer_id = la.customer_id
WHERE la.status = 'UNDER_REVIEW'
  AND DATEDIFF(?, DATE(la.submitted_at)) > ?
ORDER BY la.submitted_at, la.application_id;


-- ---------------------------------------------------------------------
-- REPORT 5: Customers without disbursement
--   EXISTS     -> the customer has at least one application
--   NOT EXISTS -> none of the customer's applications has a disbursement
--   Selecting FROM customers (not a join) returns each customer once.
-- ---------------------------------------------------------------------
-- [report5_customers_without_disbursement]
SELECT c.customer_id AS `Customer ID`,
       c.name        AS `Customer`,
       c.mobile      AS `Mobile`,
       (SELECT COUNT(*) FROM loan_applications a WHERE a.customer_id = c.customer_id) AS `Applications`
FROM customers c
WHERE EXISTS (SELECT 1
              FROM loan_applications la
              WHERE la.customer_id = c.customer_id)
  AND NOT EXISTS (SELECT 1
                  FROM loan_applications la
                  JOIN disbursements d ON d.application_id = la.application_id
                  WHERE la.customer_id = c.customer_id)
ORDER BY c.customer_id;


-- ---------------------------------------------------------------------
-- REPORT 6: Repeat applicants (more than one application)
-- ---------------------------------------------------------------------
-- [report6_repeat_applicants]
SELECT c.customer_id                          AS `Customer ID`,
       c.name                                 AS `Customer`,
       COUNT(la.application_id)               AS `Applications`,
       COALESCE(SUM(la.requested_amount), 0)  AS `Total Requested`
FROM customers c
JOIN loan_applications la ON la.customer_id = c.customer_id
GROUP BY c.customer_id, c.name
HAVING COUNT(la.application_id) > 1
ORDER BY `Applications` DESC, c.customer_id;

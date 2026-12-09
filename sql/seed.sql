-- =====================================================================
-- Mini Loan Origination - demonstration data (ALL FICTIONAL)
--
-- Run ONCE on a freshly created schema:
--   mysql -u root lending_db < sql/seed.sql
--
-- The data is built around business date 2026-10-26 (the PDF's example date).
-- Run the app with  -Dbusiness.date=2026-10-26  to reproduce the overdue
-- example exactly (one application waiting 3 days, one waiting 2 days).
--
-- Applications cover every workflow status:
--   1  Rahul   PERSONAL   EXIT              (disbursed 18 Oct, pushed to core)
--   2  Rahul   EDUCATION  UNDER_REVIEW      (submitted 23 Oct -> 3 days on 26 Oct -> OVERDUE)
--   3  Priya   PERSONAL   UNDER_REVIEW      (submitted 24 Oct -> 2 days on 26 Oct -> not overdue)
--   4  Amit    PERSONAL   APPROVED          (ready to disburse)
--   5  Amit    EDUCATION  REJECTED          (by reviewer)
--   6  Sneha   PERSONAL   REJECTED          (automatic: FOIR 52.95% - the PDF example)
--   7  Sneha   PERSONAL   DRAFT             (new application allowed after rejection)
--   8  Vikram  EDUCATION  DISBURSED         (waiting for CoreDataPush - pushed at app start-up)
--   9  Ananya  PERSONAL   CREDIT_APPROVAL   (awaiting credit approval)
--   10 Rohan   PERSONAL   EXIT              (disbursed in September -> Q3 in quarterly report)
-- Kavya (customer 8) has no applications.
-- =====================================================================

INSERT INTO customers (customer_id, name, date_of_birth, mobile, address, kyc_details, created_at) VALUES
(1, 'Rahul Sharma',  '1990-05-14', '9876500001', '12 MG Road, Connaught Place, New Delhi 110001', 'PAN: AAAPS1111A', '2026-09-01 10:00:00'),
(2, 'Priya Verma',   '1995-08-22', '9876500002', '45 Link Road, Andheri West, Mumbai 400053',     'PAN: AAAPV2222B', '2026-09-02 10:00:00'),
(3, 'Amit Patel',    '1988-01-10', '9876500003', '7 CG Road, Navrangpura, Ahmedabad 380009',      'PAN: AAAPP3333C', '2026-09-03 10:00:00'),
(4, 'Sneha Iyer',    '2000-03-05', '9876500004', '21 TTK Road, Alwarpet, Chennai 600018',         'PAN: AAAPI4444D', '2026-09-04 10:00:00'),
(5, 'Vikram Singh',  '1975-11-30', '9876500005', '3 MI Road, Jaipur 302001',                      'PAN: AAAPS5555E', '2026-09-05 10:00:00'),
(6, 'Ananya Gupta',  '2003-06-15', '9876500006', '88 80 Feet Road, Koramangala, Bengaluru 560034', 'PAN: AAAPG6666F', '2026-09-06 10:00:00'),
(7, 'Rohan Mehta',   '1968-02-20', '9876500007', '5 FC Road, Shivajinagar, Pune 411005',          'PAN: AAAPM7777G', '2026-09-07 10:00:00'),
(8, 'Kavya Nair',    '1998-07-07', '9876500008', '14 MG Road, Ernakulam, Kochi 682011',           'PAN: AAAPN8888H', '2026-09-08 10:00:00');

INSERT INTO loan_applications
(application_id, application_number, customer_id, product, branch_code, branch_name,
 requested_amount, tenure_months, monthly_income, existing_monthly_obligations,
 annual_interest_rate, proposed_emi, foir_percentage, eligible, eligibility_reasons,
 status, created_by, created_at, submitted_at, decided_at, reviewer_code, decision_reason,
 approved_amount, credit_decided_at, credit_decided_by, credit_decision_reason, application_form_path) VALUES
(1,  'LOAN-20261015-0001', 1, 'PERSONAL',  'BR001', 'New Delhi Main',
 200000.00, 24, 50000.00, 5000.00, 12.00, 9414.69, 28.8294, TRUE, NULL,
 'EXIT', 'USR01', '2026-10-15 09:30:00', '2026-10-15 10:00:00', '2026-10-16 11:00:00', 'REV01', 'Documents verified',
 200000.00, '2026-10-17 12:00:00', 'CRD01', 'Approved', 'output/application-forms/LOAN-20261015-0001.txt'),

(2,  'LOAN-20261023-0001', 1, 'EDUCATION', 'BR001', 'New Delhi Main',
 500000.00, 60, 50000.00, 0.00, 10.00, 10623.52, 21.2470, TRUE, NULL,
 'UNDER_REVIEW', 'USR01', '2026-10-23 10:30:00', '2026-10-23 11:00:00', NULL, NULL, NULL,
 NULL, NULL, NULL, NULL, NULL),

(3,  'LOAN-20261024-0001', 2, 'PERSONAL',  'BR002', 'Mumbai Andheri',
 100000.00, 12, 30000.00, 5000.00, 12.00, 8884.88, 46.2829, TRUE, NULL,
 'UNDER_REVIEW', 'USR02', '2026-10-24 15:00:00', '2026-10-24 15:30:00', NULL, NULL, NULL,
 NULL, NULL, NULL, NULL, NULL),

(4,  'LOAN-20261020-0001', 3, 'PERSONAL',  'BR002', 'Mumbai Andheri',
 300000.00, 36, 60000.00, 10000.00, 12.00, 9964.29, 33.2738, TRUE, NULL,
 'APPROVED', 'USR02', '2026-10-20 10:00:00', '2026-10-20 10:15:00', '2026-10-21 14:00:00', 'REV01', 'All checks fine',
 300000.00, '2026-10-22 16:00:00', 'CRD01', NULL, 'output/application-forms/LOAN-20261020-0001.txt'),

(5,  'LOAN-20261012-0001', 3, 'EDUCATION', 'BR003', 'Bengaluru Koramangala',
 800000.00, 84, 40000.00, 2000.00, 10.00, 13280.95, 38.2024, TRUE, NULL,
 'REJECTED', 'USR03', '2026-10-12 09:00:00', '2026-10-12 09:30:00', '2026-10-13 12:00:00', 'REV02', 'Admission letter could not be verified',
 NULL, NULL, NULL, NULL, NULL),

(6,  'LOAN-20261021-0001', 4, 'PERSONAL',  'BR001', 'New Delhi Main',
 100000.00, 12, 30000.00, 7000.00, 12.00, 8884.88, 52.9496, FALSE, 'FOIR 52.95% exceeds the maximum allowed 50%.',
 'REJECTED', 'USR01', '2026-10-21 11:00:00', '2026-10-21 11:10:00', '2026-10-21 11:10:00', 'SYSTEM', 'Failed automatic eligibility checks',
 NULL, NULL, NULL, NULL, NULL),

(7,  'LOAN-20261025-0001', 4, 'PERSONAL',  'BR003', 'Bengaluru Koramangala',
 150000.00, 24, 40000.00, 2000.00, NULL, NULL, NULL, NULL, NULL,
 'DRAFT', 'USR03', '2026-10-25 12:00:00', NULL, NULL, NULL, NULL,
 NULL, NULL, NULL, NULL, NULL),

(8,  'LOAN-20261019-0001', 5, 'EDUCATION', 'BR002', 'Mumbai Andheri',
 600000.00, 48, 70000.00, 3000.00, 10.00, 15217.55, 26.0251, TRUE, NULL,
 'DISBURSED', 'USR02', '2026-10-19 09:00:00', '2026-10-19 09:20:00', '2026-10-20 10:00:00', 'REV02', 'Verified',
 600000.00, '2026-10-23 11:00:00', 'CRD02', NULL, 'output/application-forms/LOAN-20261019-0001.txt'),

(9,  'LOAN-20261022-0001', 6, 'PERSONAL',  'BR001', 'New Delhi Main',
 80000.00, 18, 25000.00, 1000.00, 12.00, 4878.56, 23.5142, TRUE, NULL,
 'CREDIT_APPROVAL', 'USR01', '2026-10-22 13:00:00', '2026-10-22 13:30:00', '2026-10-24 10:00:00', 'REV01', 'Salary slips verified',
 NULL, NULL, NULL, NULL, NULL),

(10, 'LOAN-20260910-0001', 7, 'PERSONAL',  'BR003', 'Bengaluru Koramangala',
 250000.00, 36, 80000.00, 5000.00, 12.00, 8303.58, 16.6295, TRUE, NULL,
 'EXIT', 'USR03', '2026-09-10 10:00:00', '2026-09-10 10:30:00', '2026-09-11 11:00:00', 'REV02', 'Verified',
 250000.00, '2026-09-12 12:00:00', 'CRD02', NULL, 'output/application-forms/LOAN-20260910-0001.txt');

INSERT INTO disbursements (disbursement_id, application_id, reference, amount, disbursed_at, disbursed_by) VALUES
(1, 1,  'DISB-20261018-0001', 200000.00, '2026-10-18 10:00:00', 'OPS01'),
(2, 8,  'DISB-20261024-0001', 600000.00, '2026-10-24 12:00:00', 'OPS01'),
(3, 10, 'DISB-20260915-0001', 250000.00, '2026-09-15 15:00:00', 'OPS02');

INSERT INTO NG_CORE_BANKING (CustomerID, ApplicationID, CustomerName, Address, DOB, KYCDetails,
                             ApprovedAmount, DisbursedAmount, DisbursedDate, PushedAt) VALUES
(1, 1,  'Rahul Sharma', '12 MG Road, Connaught Place, New Delhi 110001', '1990-05-14', 'PAN: AAAPS1111A',
 200000.00, 200000.00, '2026-10-18', '2026-10-18 10:00:30'),
(7, 10, 'Rohan Mehta',  '5 FC Road, Shivajinagar, Pune 411005',          '1968-02-20', 'PAN: AAAPM7777G',
 250000.00, 250000.00, '2026-09-15', '2026-09-15 15:00:30');

INSERT INTO application_history (application_id, action, old_status, new_status, performed_by, performed_at, remarks) VALUES
-- 1: full journey to EXIT
(1, 'CREATED',                      NULL,                'DRAFT',             'USR01',     '2026-10-15 09:30:00', 'Draft application created'),
(1, 'SUBMITTED',                    'DRAFT',             'UNDER_REVIEW',      'USR01',     '2026-10-15 10:00:00', 'Submitted; EMI and FOIR calculated'),
(1, 'REVIEW_APPROVED',              'UNDER_REVIEW',      'CREDIT_APPROVAL',   'REV01',     '2026-10-16 11:00:00', 'Documents verified'),
(1, 'CREDIT_APPROVED',              'CREDIT_APPROVAL',   'APPROVED',          'CRD01',     '2026-10-17 12:00:00', 'Credit approved; Application Form generated'),
(1, 'DISBURSED',                    'APPROVED',          'DISBURSED',         'OPS01',     '2026-10-18 10:00:00', 'Reference DISB-20261018-0001, amount INR 2,00,000.00'),
(1, 'CORE_BANKING_PUSH_STARTED',    'DISBURSED',         'CORE_BANKING_PUSH', 'CORE_PUSH', '2026-10-18 10:00:30', 'Pushing to NG_CORE_BANKING'),
(1, 'CORE_BANKING_PUSH_COMPLETED',  'CORE_BANKING_PUSH', 'EXIT',              'CORE_PUSH', '2026-10-18 10:00:30', 'Record inserted into NG_CORE_BANKING'),
-- 2: under review
(2, 'CREATED',                      NULL,                'DRAFT',             'USR01',     '2026-10-23 10:30:00', 'Draft application created'),
(2, 'SUBMITTED',                    'DRAFT',             'UNDER_REVIEW',      'USR01',     '2026-10-23 11:00:00', 'Submitted; EMI and FOIR calculated'),
-- 3: under review
(3, 'CREATED',                      NULL,                'DRAFT',             'USR02',     '2026-10-24 15:00:00', 'Draft application created'),
(3, 'SUBMITTED',                    'DRAFT',             'UNDER_REVIEW',      'USR02',     '2026-10-24 15:30:00', 'Submitted; EMI and FOIR calculated'),
-- 4: approved
(4, 'CREATED',                      NULL,                'DRAFT',             'USR02',     '2026-10-20 10:00:00', 'Draft application created'),
(4, 'SUBMITTED',                    'DRAFT',             'UNDER_REVIEW',      'USR02',     '2026-10-20 10:15:00', 'Submitted; EMI and FOIR calculated'),
(4, 'REVIEW_APPROVED',              'UNDER_REVIEW',      'CREDIT_APPROVAL',   'REV01',     '2026-10-21 14:00:00', 'All checks fine'),
(4, 'CREDIT_APPROVED',              'CREDIT_APPROVAL',   'APPROVED',          'CRD01',     '2026-10-22 16:00:00', 'Credit approved; Application Form generated'),
-- 5: rejected by reviewer
(5, 'CREATED',                      NULL,                'DRAFT',             'USR03',     '2026-10-12 09:00:00', 'Draft application created'),
(5, 'SUBMITTED',                    'DRAFT',             'UNDER_REVIEW',      'USR03',     '2026-10-12 09:30:00', 'Submitted; EMI and FOIR calculated'),
(5, 'REVIEW_REJECTED',              'UNDER_REVIEW',      'REJECTED',          'REV02',     '2026-10-13 12:00:00', 'Admission letter could not be verified'),
-- 6: automatic rejection (DRAFT -> UNDER_REVIEW -> REJECTED in one transaction)
(6, 'CREATED',                      NULL,                'DRAFT',             'USR01',     '2026-10-21 11:00:00', 'Draft application created'),
(6, 'SUBMITTED',                    'DRAFT',             'UNDER_REVIEW',      'USR01',     '2026-10-21 11:10:00', 'Submitted; EMI and FOIR calculated'),
(6, 'AUTO_REJECTED',                'UNDER_REVIEW',      'REJECTED',          'SYSTEM',    '2026-10-21 11:10:00', 'FOIR 52.95% exceeds the maximum allowed 50%.'),
-- 7: draft
(7, 'CREATED',                      NULL,                'DRAFT',             'USR03',     '2026-10-25 12:00:00', 'Draft application created'),
-- 8: disbursed, waiting for CoreDataPush
(8, 'CREATED',                      NULL,                'DRAFT',             'USR02',     '2026-10-19 09:00:00', 'Draft application created'),
(8, 'SUBMITTED',                    'DRAFT',             'UNDER_REVIEW',      'USR02',     '2026-10-19 09:20:00', 'Submitted; EMI and FOIR calculated'),
(8, 'REVIEW_APPROVED',              'UNDER_REVIEW',      'CREDIT_APPROVAL',   'REV02',     '2026-10-20 10:00:00', 'Verified'),
(8, 'CREDIT_APPROVED',              'CREDIT_APPROVAL',   'APPROVED',          'CRD02',     '2026-10-23 11:00:00', 'Credit approved; Application Form generated'),
(8, 'DISBURSED',                    'APPROVED',          'DISBURSED',         'OPS01',     '2026-10-24 12:00:00', 'Reference DISB-20261024-0001, amount INR 6,00,000.00'),
-- 9: awaiting credit approval
(9, 'CREATED',                      NULL,                'DRAFT',             'USR01',     '2026-10-22 13:00:00', 'Draft application created'),
(9, 'SUBMITTED',                    'DRAFT',             'UNDER_REVIEW',      'USR01',     '2026-10-22 13:30:00', 'Submitted; EMI and FOIR calculated'),
(9, 'REVIEW_APPROVED',              'UNDER_REVIEW',      'CREDIT_APPROVAL',   'REV01',     '2026-10-24 10:00:00', 'Salary slips verified'),
-- 10: September loan, full journey to EXIT
(10, 'CREATED',                     NULL,                'DRAFT',             'USR03',     '2026-09-10 10:00:00', 'Draft application created'),
(10, 'SUBMITTED',                   'DRAFT',             'UNDER_REVIEW',      'USR03',     '2026-09-10 10:30:00', 'Submitted; EMI and FOIR calculated'),
(10, 'REVIEW_APPROVED',             'UNDER_REVIEW',      'CREDIT_APPROVAL',   'REV02',     '2026-09-11 11:00:00', 'Verified'),
(10, 'CREDIT_APPROVED',             'CREDIT_APPROVAL',   'APPROVED',          'CRD02',     '2026-09-12 12:00:00', 'Credit approved; Application Form generated'),
(10, 'DISBURSED',                   'APPROVED',          'DISBURSED',         'OPS02',     '2026-09-15 15:00:00', 'Reference DISB-20260915-0001, amount INR 2,50,000.00'),
(10, 'CORE_BANKING_PUSH_STARTED',   'DISBURSED',         'CORE_BANKING_PUSH', 'CORE_PUSH', '2026-09-15 15:00:30', 'Pushing to NG_CORE_BANKING'),
(10, 'CORE_BANKING_PUSH_COMPLETED', 'CORE_BANKING_PUSH', 'EXIT',              'CORE_PUSH', '2026-09-15 15:00:30', 'Record inserted into NG_CORE_BANKING');

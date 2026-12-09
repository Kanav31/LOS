# Mini Loan Origination Application

A menu-driven console application that takes a customer from **loan application** to
**eligibility assessment**, **review**, **credit approval**, **simulated disbursement** and a
**core-banking push**. Built for the Newgen Java and SQL Campus Assignment.

```
DRAFT → UNDER_REVIEW → CREDIT_APPROVAL → APPROVED → DISBURSED → CORE_BANKING_PUSH → EXIT
              │                │              │
              └──── REJECTED ◄─┴──────────────┘   (eligibility failure, reviewer or credit officer)
```

## Technology

| Concern | Choice |
|---|---|
| Language | Java 17 |
| Database | MySQL 8 |
| Data access | Plain JDBC (`DriverManager`, `PreparedStatement`, explicit transactions) |
| Build | Maven (single runnable jar via the shade plugin) |
| Tests | JUnit 5 |
| Money | `BigDecimal` everywhere; Indian digit grouping for display |
| Background jobs | `ScheduledExecutorService` |
| Files | Java NIO for the Application Form (.txt) and the pending-review CSV |

No frameworks (no Spring, Hibernate or Lombok). The only runtime dependency is MySQL Connector/J.

## Project structure

```
pom.xml
application-local.properties.example   ← copy to application-local.properties for your password
sql/
  schema.sql      7 tables with PK / FK / UNIQUE / CHECK constraints
  seed.sql        fictional demo data covering every status
  reports.sql     the six report queries (the app loads and runs THIS file)
src/main/java/com/lending/
  Main.java       startup: config → DB check → scheduler → menu
  model/          Customer, LoanApplication, Disbursement, enums, ...
  dao/            all SQL (one class per table + ReportDao)
  service/        business rules, workflow, transactions, the two utilities
  console/        menus, input validation, table printing
  util/           config, business date, EMI/FOIR, currency format, CSV, form, scheduler
src/main/resources/application.properties
src/test/java/com/lending/          unit tests + MySQL integration tests
docs/                                design document, ER diagram, test cases, assumptions, demo guide
output/                              generated at runtime: application-forms/ and reports/
```

## Prerequisites

* JDK 17 or newer (`java -version`)
* Maven 3.8+ (`mvn -version`)
* MySQL 8 running locally

On macOS with Homebrew, for example:

```bash
brew install openjdk@17 maven mysql@8.0
brew services start mysql@8.0
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
```

## Database setup (first time)

```bash
mysql -u root -p -e "CREATE DATABASE lending_db"
mysql -u root -p lending_db < sql/schema.sql
mysql -u root -p lending_db < sql/seed.sql      # optional demo data - run only once
```

`schema.sql` only uses `CREATE TABLE IF NOT EXISTS`; it never drops anything.

To start again from a clean demo state later (this **deletes** all data in `lending_db`):

```bash
mysql -u root -p -e "DROP DATABASE lending_db; CREATE DATABASE lending_db"
mysql -u root -p lending_db < sql/schema.sql
mysql -u root -p lending_db < sql/seed.sql
```

## Configuration

Defaults live in `src/main/resources/application.properties`:

| Key | Meaning |
|---|---|
| `db.url`, `db.username`, `db.password` | MySQL connection |
| `business.date` | empty = today; or `yyyy-MM-dd` to run "as of" that date |
| `personal.*`, `education.*` | min/max amount, min/max tenure, min income, interest rate |
| `customer.min.age`, `customer.max.age`, `eligibility.max.foir` | common eligibility rules |
| `branches` | `CODE:Name` list offered when creating an application |
| `utility.review.time` | daily run time of the overdue review utility (HH:mm) |
| `utility.review.overdue.days` | overdue after MORE than this many calendar days (2) |
| `utility.core.push.interval.seconds` | CoreDataPush polling interval (30) |
| `output.reports.directory`, `output.forms.directory` | where files are written |

**Do not put your real password in `application.properties`.** Either:

* copy `application-local.properties.example` to `application-local.properties` (git-ignored)
  in the folder you run the app from and set `db.password` there, or
* pass it on the command line: `java -Ddb.password=secret -jar ...`

Any key can be overridden the same way, e.g. `-Dbusiness.date=2026-10-26`.
All values are validated at startup, and every problem is listed with a clear message.

## Build, test and run

```bash
mvn clean compile          # compile
mvn test                   # 83 tests: unit + MySQL integration tests
mvn clean package          # builds target/mini-loan-origination.jar (runs the tests too)

java -jar target/mini-loan-origination.jar
java -Dbusiness.date=2026-10-26 -jar target/mini-loan-origination.jar   # demo date for the seed data
```

### About the tests

* **Unit tests** (EMI, FOIR, all eligibility boundaries, currency format, validation, dates, CSV)
  need no database.
* **Integration tests** (`src/test/java/com/lending/integration`) use a separate database,
  `lending_test_db`, created automatically on `localhost` with user `root` and an empty password
  (see `src/test/resources/application.properties`). They drop and recreate their own tables
  and refuse to run against any database whose name does not contain `test`.
  If MySQL is not reachable they are **skipped**, not failed.

## Using the console

```
1. Customer Management          create; search by ID, name or mobile
2. Loan Application Management  create/edit DRAFT, submit, view details, list by customer
3. Application Review           reviewer approve (→ CREDIT_APPROVAL) or reject (reason required)
4. Credit Approval              credit approve (→ APPROVED + Application Form) or reject; regenerate form
5. Loan Disbursement            disburse APPROVED loans; rollback demonstration
6. Reports                      the six SQL reports
7. Background Utilities         run overdue review / core banking push now; view run history
8. View Application History     full audit trail of one application
```

User, reviewer and officer codes (e.g. `USR01`, `REV01`, `CRD01`, `OPS01`) are typed in;
there is no login, as the assignment does not require one.

## Background utilities

| Utility | When | What |
|---|---|---|
| Overdue review | daily at `utility.review.time`, and menu 7 → 1 | finds UNDER_REVIEW applications; creates one `REVIEW_OVERDUE` alert for each one waiting **more than 2 calendar days**; writes **all** pending reviews to `output/reports/pending_reviews_yyyyMMdd.csv` |
| CoreDataPush | at startup, then every 30 s, and menu 7 → 2 | copies each DISBURSED loan into `NG_CORE_BANKING` and moves it to EXIT, in one transaction per loan |

Both record each execution in `utility_runs` (idle 30-second polls are not logged, to keep the log readable).

## Generated files

* `output/application-forms/LOAN-yyyyMMdd-NNNN.txt`: the Application Form, created at credit approval
* `output/reports/pending_reviews_yyyyMMdd.csv`: the pending-review export (date = business date)

## Known limitations

* Console only; no web UI or REST API (optional in the assignment).
* Application Forms are plain-text files, not PDFs.
* The scheduler uses fixed 24-hour periods, so a daylight-saving change shifts the daily run by an hour.
* Application numbers and generated disbursement references use 4 digits per business date (up to 9999 per day).
* See `docs/assumptions.md` for all interpretation decisions.

package com.lending.console;

import com.lending.model.Customer;
import com.lending.model.EligibilityResult;
import com.lending.model.LoanApplication;
import com.lending.model.LoanProduct;
import com.lending.model.ProductRules;
import com.lending.service.CustomerService;
import com.lending.service.LoanApplicationService;
import com.lending.util.AppConfig;
import com.lending.util.CurrencyFormatter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 2. Loan Application Management */
public class LoanApplicationMenu {

    private final ConsoleInput input;
    private final CustomerService customerService;
    private final LoanApplicationService applicationService;
    private final ApplicationDetails details;

    public LoanApplicationMenu(ConsoleInput input, CustomerService customerService,
                               LoanApplicationService applicationService, ApplicationDetails details) {
        this.input = input;
        this.customerService = customerService;
        this.applicationService = applicationService;
        this.details = details;
    }

    public void show() {
        while (true) {
            ConsolePrinter.header("LOAN APPLICATION MANAGEMENT");
            System.out.println("1. Create Draft Application");
            System.out.println("2. Edit Draft Application");
            System.out.println("3. Submit Application");
            System.out.println("4. View Application Details");
            System.out.println("5. List Applications by Customer");
            System.out.println("0. Back");
            int choice = input.readMenuChoice();
            if (choice == 0) {
                return;
            }
            try {
                switch (choice) {
                    case 1 -> createDraft();
                    case 2 -> editDraft();
                    case 3 -> submit();
                    case 4 -> details.print(input.readRequired("Application number: "));
                    case 5 -> listByCustomer();
                    default -> System.out.println("Invalid choice. Please enter a number from the menu.");
                }
            } catch (Exception e) {
                ConsolePrinter.error(e);
            }
        }
    }

    private void createDraft() throws Exception {
        ConsolePrinter.subHeader("New Draft Application");
        long customerId = input.readPositiveLong("Customer ID: ");
        Customer customer = customerService.findById(customerId);
        if (customer == null) {
            System.out.println("No customer found with ID " + customerId + ". Create the customer first.");
            return;
        }
        System.out.println("Customer: " + customer.getName() + " (mobile " + customer.getMobile() + ")");

        LoanApplication draft = new LoanApplication();
        draft.setCustomerId(customerId);
        draft.setProduct(chooseProduct());
        applicationService.checkNoActiveApplication(customerId, draft.getProduct());
        draft.setBranchCode(chooseBranch());
        printProductRules(draft.getProduct());
        System.out.println("Financial details can be left blank now and filled in later with 'Edit'.");
        readFinancialDetails(draft);
        draft.setCreatedBy(input.readRequired("Your user code (e.g. USR01): "));

        LoanApplication saved = applicationService.createDraft(draft);
        ConsolePrinter.success("Draft application " + saved.getApplicationNumber() + " created (status DRAFT).");
    }

    private void editDraft() throws Exception {
        String number = input.readRequired("Application number: ");
        LoanApplication current = applicationService.getByNumber(number);
        ApplicationView.printApplication(current, null);
        System.out.println();
        System.out.println("Enter new values. Press Enter to keep the current value.");

        LoanApplication changes = new LoanApplication();
        changes.setApplicationNumber(current.getApplicationNumber());
        String branch = input.readOptional("Branch code [" + current.getBranchCode() + "]: ");
        changes.setBranchCode(branch == null ? current.getBranchCode() : branch.toUpperCase());
        BigDecimal amount = input.readOptionalAmount("Requested amount [" + show(current.getRequestedAmount()) + "]: ");
        changes.setRequestedAmount(amount == null ? current.getRequestedAmount() : amount);
        Integer tenure = input.readOptionalTenure("Tenure months [" + current.getTenureMonths() + "]: ");
        changes.setTenureMonths(tenure == null ? current.getTenureMonths() : tenure);
        BigDecimal income = input.readOptionalAmount("Monthly net income [" + show(current.getMonthlyIncome()) + "]: ");
        changes.setMonthlyIncome(income == null ? current.getMonthlyIncome() : income);
        BigDecimal obligations = input.readOptionalAmount("Existing monthly obligations ["
                + show(current.getExistingMonthlyObligations()) + "]: ");
        changes.setExistingMonthlyObligations(obligations == null ? current.getExistingMonthlyObligations() : obligations);
        String userCode = input.readRequired("Your user code: ");

        LoanApplication updated = applicationService.editDraft(changes, userCode);
        ConsolePrinter.success("Draft " + updated.getApplicationNumber() + " updated.");
    }

    private void submit() throws Exception {
        String number = input.readRequired("Application number to submit: ");
        String userCode = input.readRequired("Your user code: ");
        EligibilityResult result = applicationService.submit(number, userCode);
        ApplicationView.printEligibilityResult(number, result);
    }

    private void listByCustomer() throws Exception {
        long customerId = input.readPositiveLong("Customer ID: ");
        ApplicationView.printApplicationList(applicationService.listByCustomer(customerId));
    }

    private void readFinancialDetails(LoanApplication draft) {
        draft.setRequestedAmount(input.readOptionalAmount("Requested amount (INR)        : "));
        draft.setTenureMonths(input.readOptionalTenure("Tenure (months)               : "));
        draft.setMonthlyIncome(input.readOptionalAmount("Monthly net income (INR)      : "));
        draft.setExistingMonthlyObligations(input.readOptionalAmount("Existing monthly obligations  : "));
    }

    private LoanProduct chooseProduct() {
        while (true) {
            String value = input.readRequired("Product (1 = PERSONAL, 2 = EDUCATION): ");
            if (value.equals("1")) {
                return LoanProduct.PERSONAL;
            }
            if (value.equals("2")) {
                return LoanProduct.EDUCATION;
            }
            LoanProduct product = LoanProduct.fromText(value);
            if (product != null) {
                return product;
            }
            System.out.println("  Please enter 1 or 2.");
        }
    }

    private String chooseBranch() {
        Map<String, String> branches = AppConfig.getBranches();
        List<String> codes = new ArrayList<>(branches.keySet());
        System.out.println("Branches:");
        for (int i = 0; i < codes.size(); i++) {
            System.out.println("  " + (i + 1) + ". " + codes.get(i) + " - " + branches.get(codes.get(i)));
        }
        while (true) {
            String value = input.readRequired("Choose branch (number): ");
            try {
                int index = Integer.parseInt(value) - 1;
                if (index >= 0 && index < codes.size()) {
                    return codes.get(index);
                }
            } catch (NumberFormatException e) {
                // invalid number: message below
            }
            System.out.println("  Please enter a number between 1 and " + codes.size() + ".");
        }
    }

    private void printProductRules(LoanProduct product) {
        ProductRules rules = AppConfig.getProductRules(product);
        System.out.println(product + " rules: amount " + CurrencyFormatter.formatInr(rules.getMinAmount()) + " to "
                + CurrencyFormatter.formatInr(rules.getMaxAmount()) + ", tenure " + rules.getMinTenureMonths()
                + "-" + rules.getMaxTenureMonths() + " months, min income "
                + CurrencyFormatter.formatInr(rules.getMinMonthlyIncome()) + ", rate "
                + CurrencyFormatter.formatPercent(rules.getAnnualInterestRate()));
    }

    private static String show(BigDecimal amount) {
        return amount == null ? "blank" : amount.toPlainString();
    }
}

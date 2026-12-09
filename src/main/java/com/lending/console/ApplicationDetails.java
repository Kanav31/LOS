package com.lending.console;

import com.lending.model.Customer;
import com.lending.model.LoanApplication;
import com.lending.service.BusinessException;
import com.lending.service.CustomerService;
import com.lending.service.DisbursementService;
import com.lending.service.LoanApplicationService;

import java.sql.SQLException;

/**
 * "View application details" is needed in several menus (application, review, credit,
 * disbursement). This class loads everything once and prints it.
 */
public class ApplicationDetails {

    private final CustomerService customerService;
    private final LoanApplicationService applicationService;
    private final DisbursementService disbursementService;

    public ApplicationDetails(CustomerService customerService, LoanApplicationService applicationService,
                              DisbursementService disbursementService) {
        this.customerService = customerService;
        this.applicationService = applicationService;
        this.disbursementService = disbursementService;
    }

    public void print(String applicationNumber) throws BusinessException, SQLException {
        LoanApplication application = applicationService.getByNumber(applicationNumber.trim());
        Customer customer = customerService.findById(application.getCustomerId());
        ApplicationView.printCustomer(customer);
        ApplicationView.printApplication(application,
                disbursementService.findByApplicationId(application.getApplicationId()));
    }
}

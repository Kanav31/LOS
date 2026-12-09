package com.lending.service;

import com.lending.dao.CustomerDao;
import com.lending.model.Customer;
import com.lending.util.BusinessDateUtil;
import com.lending.util.DatabaseUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Customer creation, validation and search. */
public class CustomerService {

    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_ADDRESS_LENGTH = 255;
    private static final int MAX_KYC_LENGTH = 100;
    private static final String TEN_DIGITS = "\\d{10}";

    private final CustomerDao customerDao = new CustomerDao();

    /**
     * Validates and saves a new customer.
     * The age rule (21-60) is NOT checked here: the PDF says age is checked "on submission".
     */
    public Customer createCustomer(Customer customer) throws BusinessException, SQLException {
        List<String> errors = validateCustomerDetails(customer, BusinessDateUtil.today());
        if (!errors.isEmpty()) {
            throw new BusinessException("Customer is not valid: " + String.join("; ", errors));
        }
        customer.setName(customer.getName().trim());
        customer.setCreatedAt(BusinessDateUtil.now());

        try (Connection connection = DatabaseUtil.getConnection()) {
            Customer existing = customerDao.findByMobile(connection, customer.getMobile());
            if (existing != null) {
                throw duplicateMobileError(existing);
            }
            customer.setCustomerId(customerDao.insert(connection, customer));
            return customer;
        } catch (SQLException e) {
            // Two users saving the same mobile at the same moment: the UNIQUE constraint catches it.
            if (DatabaseUtil.isDuplicateKeyError(e)) {
                throw new BusinessException("Mobile number " + customer.getMobile() + " is already registered.", e);
            }
            throw e;
        }
    }

    /** Returns every validation problem (empty list when valid). Static so it can be unit-tested without a DB. */
    public static List<String> validateCustomerDetails(Customer customer, LocalDate businessDate) {
        List<String> errors = new ArrayList<>();
        if (isBlank(customer.getName())) {
            errors.add("Name must not be empty");
        } else if (customer.getName().trim().length() > MAX_NAME_LENGTH) {
            errors.add("Name must be at most " + MAX_NAME_LENGTH + " characters");
        }
        if (customer.getDateOfBirth() == null) {
            errors.add("Date of birth is required");
        } else if (customer.getDateOfBirth().isAfter(businessDate)) {
            errors.add("Date of birth cannot be in the future");
        }
        if (!isValidMobile(customer.getMobile())) {
            errors.add("Mobile number must contain exactly 10 digits");
        }
        if (isBlank(customer.getAddress()) || customer.getAddress().length() > MAX_ADDRESS_LENGTH) {
            errors.add("Address is required (max " + MAX_ADDRESS_LENGTH + " characters)");
        }
        if (isBlank(customer.getKycDetails()) || customer.getKycDetails().length() > MAX_KYC_LENGTH) {
            errors.add("KYC details are required (max " + MAX_KYC_LENGTH + " characters)");
        }
        return errors;
    }

    public static boolean isValidMobile(String mobile) {
        return mobile != null && mobile.matches(TEN_DIGITS);
    }

    public Customer findById(long customerId) throws SQLException {
        try (Connection connection = DatabaseUtil.getConnection()) {
            return customerDao.findById(connection, customerId);
        }
    }

    public Customer findByMobile(String mobile) throws SQLException {
        try (Connection connection = DatabaseUtil.getConnection()) {
            return customerDao.findByMobile(connection, mobile);
        }
    }

    public List<Customer> searchByName(String namePart) throws BusinessException, SQLException {
        if (isBlank(namePart)) {
            throw new BusinessException("Enter at least one character of the name to search.");
        }
        try (Connection connection = DatabaseUtil.getConnection()) {
            return customerDao.searchByName(connection, namePart.trim());
        }
    }

    private BusinessException duplicateMobileError(Customer existing) {
        return new BusinessException("Mobile number " + existing.getMobile()
                + " is already registered to customer ID " + existing.getCustomerId()
                + " (" + existing.getName() + "). Search by mobile to reuse this customer.");
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}

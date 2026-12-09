package com.lending.service;

import com.lending.model.Customer;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Customer field validation (no database needed). Duplicate mobile is tested in the integration tests. */
class CustomerValidationTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 10, 26);

    private static Customer valid() {
        return new Customer("Rahul Sharma", LocalDate.of(1990, 5, 14), "9876543210",
                "12 MG Road, New Delhi", "PAN: AAAPS1111A");
    }

    private static List<String> validate(Customer customer) {
        return CustomerService.validateCustomerDetails(customer, BUSINESS_DATE);
    }

    @Test
    void shouldAcceptValidCustomer() {
        assertTrue(validate(valid()).isEmpty());
    }

    @Test
    void shouldRejectEmptyName() {
        Customer customer = valid();
        customer.setName("   ");
        assertEquals(List.of("Name must not be empty"), validate(customer));
    }

    @Test
    void shouldRejectMobileWithFewerThanTenDigits() {
        Customer customer = valid();
        customer.setMobile("987654321");
        assertEquals(List.of("Mobile number must contain exactly 10 digits"), validate(customer));
    }

    @Test
    void shouldRejectMobileWithMoreThanTenDigits() {
        Customer customer = valid();
        customer.setMobile("98765432101");
        assertEquals(1, validate(customer).size());
    }

    @Test
    void shouldRejectMobileContainingLetters() {
        Customer customer = valid();
        customer.setMobile("98765abcde");
        assertEquals(List.of("Mobile number must contain exactly 10 digits"), validate(customer));
    }

    @Test
    void shouldRejectFutureDateOfBirth() {
        Customer customer = valid();
        customer.setDateOfBirth(BUSINESS_DATE.plusDays(1));
        assertEquals(List.of("Date of birth cannot be in the future"), validate(customer));
    }

    @Test
    void shouldAcceptDateOfBirthEqualToBusinessDate() {
        // Not in the future; the age rule (21-60) is applied later, at submission.
        Customer customer = valid();
        customer.setDateOfBirth(BUSINESS_DATE);
        assertTrue(validate(customer).isEmpty());
    }

    @Test
    void shouldReportAllProblemsAtOnce() {
        Customer customer = new Customer("", null, "12", "", "");
        assertEquals(5, validate(customer).size());
    }
}

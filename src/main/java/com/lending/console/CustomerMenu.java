package com.lending.console;

import com.lending.model.Customer;
import com.lending.service.CustomerService;

import java.time.LocalDate;

/** 1. Customer Management */
public class CustomerMenu {

    private final ConsoleInput input;
    private final CustomerService customerService;

    public CustomerMenu(ConsoleInput input, CustomerService customerService) {
        this.input = input;
        this.customerService = customerService;
    }

    public void show() {
        while (true) {
            ConsolePrinter.header("CUSTOMER MANAGEMENT");
            System.out.println("1. Create Customer");
            System.out.println("2. Search by Customer ID");
            System.out.println("3. Search by Name");
            System.out.println("4. Search by Mobile");
            System.out.println("0. Back");
            int choice = input.readMenuChoice();
            if (choice == 0) {
                return;
            }
            try {
                switch (choice) {
                    case 1 -> createCustomer();
                    case 2 -> searchById();
                    case 3 -> searchByName();
                    case 4 -> searchByMobile();
                    default -> System.out.println("Invalid choice. Please enter a number from the menu.");
                }
            } catch (Exception e) {
                ConsolePrinter.error(e);
            }
        }
    }

    private void createCustomer() throws Exception {
        ConsolePrinter.subHeader("New Customer (fictional data only)");
        String name = input.readRequired("Full name             : ");
        LocalDate dateOfBirth = input.readDate("Date of birth (yyyy-MM-dd): ");
        String mobile = input.readRequired("Mobile (10 digits)    : ");
        String address = input.readRequired("Address               : ");
        String kyc = input.readRequired("KYC details (e.g. PAN: ABCDE1234F): ");

        Customer saved = customerService.createCustomer(new Customer(name, dateOfBirth, mobile, address, kyc));
        ConsolePrinter.success("Customer created with ID " + saved.getCustomerId());
        ApplicationView.printCustomer(saved);
    }

    private void searchById() throws Exception {
        long customerId = input.readPositiveLong("Customer ID: ");
        Customer customer = customerService.findById(customerId);
        if (customer == null) {
            System.out.println("No customer found with ID " + customerId + ".");
        } else {
            ApplicationView.printCustomer(customer);
        }
    }

    private void searchByName() throws Exception {
        String name = input.readRequired("Name (or part of it): ");
        ApplicationView.printCustomerList(customerService.searchByName(name));
    }

    private void searchByMobile() throws Exception {
        String mobile = input.readRequired("Mobile: ");
        Customer customer = customerService.findByMobile(mobile);
        if (customer == null) {
            System.out.println("No customer found with mobile " + mobile + ".");
        } else {
            ApplicationView.printCustomer(customer);
        }
    }
}

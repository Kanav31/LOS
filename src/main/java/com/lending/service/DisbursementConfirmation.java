package com.lending.service;

import com.lending.model.Disbursement;

/** What the console needs to print the "DISBURSEMENT SUCCESSFUL" confirmation. */
public class DisbursementConfirmation {

    private final String applicationNumber;
    private final String customerName;
    private final Disbursement disbursement;

    public DisbursementConfirmation(String applicationNumber, String customerName, Disbursement disbursement) {
        this.applicationNumber = applicationNumber;
        this.customerName = customerName;
        this.disbursement = disbursement;
    }

    public String getApplicationNumber() {
        return applicationNumber;
    }

    public String getCustomerName() {
        return customerName;
    }

    public Disbursement getDisbursement() {
        return disbursement;
    }
}

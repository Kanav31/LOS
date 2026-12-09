package com.lending.model;

/**
 * All workflow stages of a loan application.
 *
 * Normal flow:
 * DRAFT -> UNDER_REVIEW -> CREDIT_APPROVAL -> APPROVED -> DISBURSED -> CORE_BANKING_PUSH -> EXIT
 *
 * REJECTED can be reached from submission (failed eligibility), reviewer decision
 * or credit approval. The allowed transitions are checked in the service classes.
 */
public enum ApplicationStatus {
    DRAFT,
    UNDER_REVIEW,
    CREDIT_APPROVAL,
    APPROVED,
    REJECTED,
    DISBURSED,
    CORE_BANKING_PUSH,
    EXIT;

    /**
     * "Active" applications block a second application for the same product.
     * The PDF lists DRAFT, UNDER_REVIEW and APPROVED; CREDIT_APPROVAL sits between
     * UNDER_REVIEW and APPROVED, so it is active as well.
     */
    public boolean isActive() {
        return this == DRAFT || this == UNDER_REVIEW || this == CREDIT_APPROVAL || this == APPROVED;
    }
}

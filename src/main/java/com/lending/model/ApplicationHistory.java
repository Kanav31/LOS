package com.lending.model;

import java.time.LocalDateTime;

/** One audit-trail entry: who did what to an application, and when. */
public class ApplicationHistory {

    // Action names written to application_history.action
    public static final String ACTION_CREATED = "CREATED";
    public static final String ACTION_EDITED = "EDITED";
    public static final String ACTION_SUBMITTED = "SUBMITTED";
    public static final String ACTION_AUTO_REJECTED = "AUTO_REJECTED";
    public static final String ACTION_REVIEW_APPROVED = "REVIEW_APPROVED";
    public static final String ACTION_REVIEW_REJECTED = "REVIEW_REJECTED";
    public static final String ACTION_CREDIT_APPROVED = "CREDIT_APPROVED";
    public static final String ACTION_CREDIT_REJECTED = "CREDIT_REJECTED";
    public static final String ACTION_DISBURSED = "DISBURSED";
    public static final String ACTION_CORE_PUSH_STARTED = "CORE_BANKING_PUSH_STARTED";
    public static final String ACTION_CORE_PUSH_COMPLETED = "CORE_BANKING_PUSH_COMPLETED";

    private long historyId;
    private long applicationId;
    private String action;
    private ApplicationStatus oldStatus;   // null for the first CREATED entry
    private ApplicationStatus newStatus;
    private String performedBy;
    private LocalDateTime performedAt;
    private String remarks;

    public ApplicationHistory() {
    }

    public ApplicationHistory(long applicationId, String action, ApplicationStatus oldStatus,
                              ApplicationStatus newStatus, String performedBy, String remarks) {
        this.applicationId = applicationId;
        this.action = action;
        this.oldStatus = oldStatus;
        this.newStatus = newStatus;
        this.performedBy = performedBy;
        this.remarks = remarks;
    }

    public long getHistoryId() {
        return historyId;
    }

    public void setHistoryId(long historyId) {
        this.historyId = historyId;
    }

    public long getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(long applicationId) {
        this.applicationId = applicationId;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public ApplicationStatus getOldStatus() {
        return oldStatus;
    }

    public void setOldStatus(ApplicationStatus oldStatus) {
        this.oldStatus = oldStatus;
    }

    public ApplicationStatus getNewStatus() {
        return newStatus;
    }

    public void setNewStatus(ApplicationStatus newStatus) {
        this.newStatus = newStatus;
    }

    public String getPerformedBy() {
        return performedBy;
    }

    public void setPerformedBy(String performedBy) {
        this.performedBy = performedBy;
    }

    public LocalDateTime getPerformedAt() {
        return performedAt;
    }

    public void setPerformedAt(LocalDateTime performedAt) {
        this.performedAt = performedAt;
    }

    public String getRemarks() {
        return remarks;
    }

    public void setRemarks(String remarks) {
        this.remarks = remarks;
    }
}

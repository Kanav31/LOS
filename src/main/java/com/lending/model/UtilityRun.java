package com.lending.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** One execution of a background utility, as stored in utility_runs. */
public class UtilityRun {

    public static final String RESULT_RUNNING = "RUNNING";
    public static final String RESULT_SUCCESS = "SUCCESS";
    public static final String RESULT_PARTIAL = "PARTIAL";
    public static final String RESULT_FAILED = "FAILED";

    public static final String TRIGGER_SCHEDULER = "SCHEDULER";
    public static final String TRIGGER_MANUAL = "MANUAL";

    private long runId;
    private String utilityName;
    private String triggeredBy;
    private LocalDate businessDate;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    private String result;
    private int applicationsProcessed;
    private int alertsCreated;
    private String outputFile;
    private String errorMessage;

    public long getRunId() {
        return runId;
    }

    public void setRunId(long runId) {
        this.runId = runId;
    }

    public String getUtilityName() {
        return utilityName;
    }

    public void setUtilityName(String utilityName) {
        this.utilityName = utilityName;
    }

    public String getTriggeredBy() {
        return triggeredBy;
    }

    public void setTriggeredBy(String triggeredBy) {
        this.triggeredBy = triggeredBy;
    }

    public LocalDate getBusinessDate() {
        return businessDate;
    }

    public void setBusinessDate(LocalDate businessDate) {
        this.businessDate = businessDate;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(LocalDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public int getApplicationsProcessed() {
        return applicationsProcessed;
    }

    public void setApplicationsProcessed(int applicationsProcessed) {
        this.applicationsProcessed = applicationsProcessed;
    }

    public int getAlertsCreated() {
        return alertsCreated;
    }

    public void setAlertsCreated(int alertsCreated) {
        this.alertsCreated = alertsCreated;
    }

    public String getOutputFile() {
        return outputFile;
    }

    public void setOutputFile(String outputFile) {
        this.outputFile = outputFile;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }
}

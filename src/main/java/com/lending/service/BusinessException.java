package com.lending.service;

/**
 * Thrown when a business rule is broken, for example an invalid status transition
 * or a duplicate mobile number. The message is written for the end user and is
 * shown as-is in the console.
 */
public class BusinessException extends Exception {

    public BusinessException(String message) {
        super(message);
    }

    public BusinessException(String message, Throwable cause) {
        super(message, cause);
    }
}

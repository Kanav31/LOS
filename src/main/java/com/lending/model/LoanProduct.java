package com.lending.model;

/** The two loan products supported by the application. */
public enum LoanProduct {
    PERSONAL,
    EDUCATION;

    /**
     * Converts user text such as "personal" into a LoanProduct.
     * Returns null when the text is not a valid product.
     */
    public static LoanProduct fromText(String text) {
        if (text == null) {
            return null;
        }
        for (LoanProduct product : values()) {
            if (product.name().equalsIgnoreCase(text.trim())) {
                return product;
            }
        }
        return null;
    }
}

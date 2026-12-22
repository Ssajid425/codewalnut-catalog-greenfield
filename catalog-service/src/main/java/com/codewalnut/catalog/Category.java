package com.codewalnut.catalog;

import java.util.Arrays;
import java.util.Optional;

public enum Category {
    TOOLS, OFFICE, ELECTRONICS;

    /** Exact, case-sensitive match on the enum name; no exceptions for unknown values. */
    public static Optional<Category> parse(String value) {
        return Arrays.stream(values()).filter(c -> c.name().equals(value)).findFirst();
    }
}

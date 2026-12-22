package com.campus.lostandfound.model;

/**
 * Lifecycle status of a reported item.
 */
public enum ItemStatus {
    LOST("Lost"),
    FOUND("Found"),
    RETURNED("Returned");

    private final String displayName;

    ItemStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}

package com.campus.lostandfound.model;

import com.campus.lostandfound.exception.InvalidItemDataException;

/**
 * Concrete entity representing an item found on campus and registered for return.
 */
public class FoundItem extends Item {
    private static final long serialVersionUID = 1L;

    private String storageLocation;
    private boolean handedToSecurity;

    public FoundItem(String name, ItemCategory category, String description, String location,
                     User reporter, String storageLocation, boolean handedToSecurity) {
        super(name, category, description, location, ItemStatus.FOUND, reporter);
        setStorageLocation(storageLocation);
        this.handedToSecurity = handedToSecurity;
    }

    public String getStorageLocation() {
        return storageLocation;
    }

    public final void setStorageLocation(String storageLocation) {
        if (storageLocation == null || storageLocation.trim().isEmpty()) {
            throw new InvalidItemDataException("Storage/drop-off location is required for a found item.");
        }
        this.storageLocation = storageLocation.trim();
    }

    public boolean isHandedToSecurity() {
        return handedToSecurity;
    }

    public void setHandedToSecurity(boolean handedToSecurity) {
        this.handedToSecurity = handedToSecurity;
    }

    @Override
    public String getReportType() {
        return "FOUND";
    }

    @Override
    protected void hideSpecificDetails(String text) {
        this.storageLocation = text;
        this.handedToSecurity = false;
    }

    @Override
    public String getSpecificDetails() {
        return "Stored At: " + storageLocation
                + " | Security Desk: " + (handedToSecurity ? "Yes" : "No (Held by Finder)");
    }
}

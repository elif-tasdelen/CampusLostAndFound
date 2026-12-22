package com.campus.lostandfound.model;

import com.campus.lostandfound.exception.InvalidClaimException;
import com.campus.lostandfound.exception.InvalidItemDataException;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Abstract base entity representing any lost or found campus item.
 * Demonstrates abstraction, encapsulation, inheritance, and polymorphism via {@link Reportable}.
 */
public abstract class Item implements Reportable {
    private static final long serialVersionUID = 1L;
    protected static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final String id;
    private String name;
    private ItemCategory category;
    private String description;
    private String location;
    private ItemStatus status;
    private final User reporter;
    private final LocalDateTime reportedAt;
    private final List<OwnershipClaim> claims;

    protected Item(String name, ItemCategory category, String description, String location,
                   ItemStatus initialStatus, User reporter) {
        this.id = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        setName(name);
        setCategory(category);
        setDescription(description);
        setLocation(location);
        if (initialStatus == null) {
            throw new InvalidItemDataException("Initial item status cannot be null.");
        }
        if (reporter == null) {
            throw new InvalidItemDataException("Reporter user cannot be null.");
        }
        this.status = initialStatus;
        this.reporter = reporter;
        this.reportedAt = LocalDateTime.now();
        this.claims = new ArrayList<>();
    }

    @Override
    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public final void setName(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new InvalidItemDataException("Item name cannot be empty.");
        }
        this.name = name.trim();
    }

    public ItemCategory getCategory() {
        return category;
    }

    public final void setCategory(ItemCategory category) {
        if (category == null) {
            throw new InvalidItemDataException("Item category must be selected.");
        }
        this.category = category;
    }

    public String getDescription() {
        return description;
    }

    public final void setDescription(String description) {
        if (description == null || description.trim().length() < 3) {
            throw new InvalidItemDataException("Description must be at least 3 characters.");
        }
        this.description = description.trim();
    }

    public String getLocation() {
        return location;
    }

    public final void setLocation(String location) {
        if (location == null || location.trim().isEmpty()) {
            throw new InvalidItemDataException("Campus location cannot be empty.");
        }
        this.location = location.trim();
    }

    public ItemStatus getStatus() {
        return status;
    }

    public void setStatus(ItemStatus status) {
        if (status == null) {
            throw new InvalidItemDataException("Item status cannot be null.");
        }
        this.status = status;
    }

    @Override
    public User getReporter() {
        return reporter;
    }

    @Override
    public LocalDateTime getReportedAt() {
        return reportedAt;
    }

    public String getFormattedReportedAt() {
        return reportedAt.format(DATE_FORMATTER);
    }

    public List<OwnershipClaim> getClaims() {
        return Collections.unmodifiableList(claims);
    }

    public void addClaim(OwnershipClaim claim) {
        if (claim == null) {
            throw new InvalidClaimException("Ownership claim cannot be null.");
        }
        if (this.status == ItemStatus.RETURNED) {
            throw new InvalidClaimException("Cannot submit a claim for an item that has already been returned.");
        }
        this.claims.add(claim);
    }

    public void approveClaim(String claimId) {
        OwnershipClaim target = claims.stream()
                .filter(c -> c.getClaimId().equals(claimId))
                .findFirst()
                .orElseThrow(() -> new InvalidClaimException("Claim not found: " + claimId));

        for (OwnershipClaim claim : claims) {
            if (claim.getClaimId().equals(claimId)) {
                claim.setStatus(ClaimStatus.APPROVED);
            } else if (claim.getStatus() == ClaimStatus.PENDING) {
                claim.setStatus(ClaimStatus.REJECTED);
            }
        }
        this.status = ItemStatus.RETURNED;
        target.setStatus(ClaimStatus.APPROVED);
    }

    @Override
    public boolean validateReport() {
        return name != null && !name.isBlank()
                && category != null
                && location != null && !location.isBlank()
                && reporter != null;
    }

    /**
     * Polymorphic detail string provided by concrete subclasses ({@link LostItem} and {@link FoundItem}).
     */
    public abstract String getSpecificDetails();

    @Override
    public String getReportSummary() {
        return String.format("[%s] %s (%s) - Location: %s | Status: %s | Reporter: %s",
                getReportType(), name, category.getDisplayName(), location,
                status.getDisplayName(), reporter.getFullName());
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Item item)) return false;
        return Objects.equals(id, item.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}

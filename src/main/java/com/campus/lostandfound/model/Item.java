package com.campus.lostandfound.model;

import com.campus.lostandfound.exception.InvalidClaimException;
import com.campus.lostandfound.exception.InvalidItemDataException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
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

    private static final String HIDDEN = "Only the admin can see this.";

    private final String id;
    private String name;
    private ItemCategory category;
    private String description;
    private String location;
    private ItemStatus status;
    private User reporter;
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
        if (this.status != ItemStatus.FOUND) {
            throw new InvalidClaimException("Only items with status Found can be claimed. This item is "
                    + this.status.getDisplayName() + ".");
        }
        if (claim.getClaimant().equals(this.reporter)) {
            throw new InvalidClaimException("You cannot claim an item that you reported yourself.");
        }
        for (OwnershipClaim existing : claims) {
            if (existing.getStatus() == ClaimStatus.PENDING && existing.getClaimant().equals(claim.getClaimant())) {
                throw new InvalidClaimException("You already have a pending claim for this item.");
            }
        }
        this.claims.add(claim);
    }

    public void approveClaim(String claimId) {
        OwnershipClaim target = findPendingClaim(claimId);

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

    /**
     * Rejects one pending claim. The item status stays the same, so new claims are still possible.
     */
    public void rejectClaim(String claimId) {
        findPendingClaim(claimId).setStatus(ClaimStatus.REJECTED);
    }

    private OwnershipClaim findPendingClaim(String claimId) {
        OwnershipClaim claim = claims.stream()
                .filter(c -> c.getClaimId().equals(claimId))
                .findFirst()
                .orElseThrow(() -> new InvalidClaimException("Claim not found: " + claimId));
        if (claim.getStatus() != ClaimStatus.PENDING) {
            throw new InvalidClaimException("This claim is already " + claim.getStatus().getDisplayName() + ".");
        }
        return claim;
    }

    /**
     * Used by the server for a newly received report: the reporter is the logged-in user,
     * and any claims or status set by the client are dropped.
     */
    public void startAsNewReport(User loggedInUser) {
        this.reporter = loggedInUser;
        this.claims.clear();
        this.status = ItemStatus.valueOf(getReportType()); // "LOST" or "FOUND"
    }

    /**
     * Returns an independent deep copy, so it can be sent or changed without touching this object.
     */
    public Item copy() {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
                out.writeObject(this);
            }
            try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
                return (Item) in.readObject();
            }
        } catch (IOException | ClassNotFoundException e) {
            throw new IllegalStateException("Item could not be copied.", e);
        }
    }

    /**
     * Returns the copy that a student may see. Claims of other people are always removed.
     * The details are hidden too, so nobody can use them to write a fake claim. Only the reporter
     * and the person whose claim was approved keep the details.
     */
    public Item copyFor(User viewer) {
        Item copy = copy();
        copy.claims.removeIf(claim -> !claim.getClaimant().equals(viewer));
        boolean approved = copy.claims.stream().anyMatch(claim -> claim.getStatus() == ClaimStatus.APPROVED);
        if (!reporter.equals(viewer) && !approved) {
            copy.description = HIDDEN;
            copy.location = HIDDEN;
            copy.reporter = new User("Hidden", "hidden", "hidden@baskent.edu.tr", "");
            copy.hideSpecificDetails(HIDDEN);
        }
        return copy;
    }

    /**
     * Students may delete only their own lost reports, for example after finding the item.
     * Found items stay until the admin deletes them, because other people can have requests on them.
     */
    public boolean canBeDeletedBy(User student) {
        return getReportType().equals("LOST") && reporter.equals(student);
    }

    public boolean areDetailsHidden() {
        return HIDDEN.equals(description);
    }

    /**
     * Each subclass overwrites its own detail fields with the given text.
     */
    protected abstract void hideSpecificDetails(String text);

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

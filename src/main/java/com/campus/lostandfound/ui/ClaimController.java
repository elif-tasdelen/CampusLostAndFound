package com.campus.lostandfound.ui;

import com.campus.lostandfound.exception.InvalidClaimException;
import com.campus.lostandfound.exception.InvalidItemDataException;
import com.campus.lostandfound.model.ClaimStatus;
import com.campus.lostandfound.model.Item;
import com.campus.lostandfound.model.ItemStatus;
import com.campus.lostandfound.model.OwnershipClaim;
import com.campus.lostandfound.network.NetworkClient;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;

/**
 * Controller for viewing item ownership claims, submitting a new claim,
 * and approving a claim to mark an item as Returned.
 */
public class ClaimController {

    @FXML
    private Label itemTitleLabel;
    @FXML
    private Label itemMetaLabel;
    @FXML
    private Label itemLocationLabel;
    @FXML
    private Label itemSpecificLabel;
    @FXML
    private ListView<OwnershipClaim> claimsListView;
    @FXML
    private Label selectedClaimDetailLabel;
    @FXML
    private Button approveClaimButton;
    @FXML
    private TextArea proofArea;
    @FXML
    private TextField contactNoteField;
    @FXML
    private Label claimErrorLabel;
    @FXML
    private Button submitClaimButton;

    private final AppSession session = AppSession.getInstance();
    private boolean waitingForAnswer = false;

    @FXML
    public void initialize() {
        refreshView();

        claimsListView.getSelectionModel().selectedItemProperty().addListener((obs, oldC, newC) -> {
            if (newC == null) {
                selectedClaimDetailLabel.setText("Select a claim above to inspect proof details.");
                approveClaimButton.setDisable(true);
            } else {
                selectedClaimDetailLabel.setText("Claimant: " + newC.getClaimant().getFullName()
                        + " (" + newC.getClaimant().getEmail() + ")\n"
                        + "Proof: " + newC.getProofDescription()
                        + (newC.getContactNote().isEmpty() ? "" : "\nNote: " + newC.getContactNote()));
                Item current = session.getSelectedItem();
                boolean canApprove = current != null
                        && current.getStatus() != ItemStatus.RETURNED
                        && newC.getStatus() == ClaimStatus.PENDING;
                approveClaimButton.setDisable(!canApprove);
            }
        });

        // Listen for real-time item updates pushed by the server
        session.setOnItemsChanged(this::refreshView);
    }

    private void refreshView() {
        Item item = session.getSelectedItem();
        if (item == null) {
            return;
        }
        itemTitleLabel.setText(item.getName() + " [" + item.getId() + "]");
        itemMetaLabel.setText("Type: " + item.getReportType()
                + " | Category: " + item.getCategory().getDisplayName()
                + " | Status: " + item.getStatus().getDisplayName()
                + " | Reporter: " + item.getReporter().getFullName());
        itemLocationLabel.setText("Location: " + item.getLocation());
        itemSpecificLabel.setText(item.getSpecificDetails());

        claimsListView.getItems().setAll(item.getClaims());
        boolean alreadyReturned = item.getStatus() == ItemStatus.RETURNED;
        submitClaimButton.setDisable(alreadyReturned || waitingForAnswer);
        approveClaimButton.setDisable(true);
        if (alreadyReturned) {
            claimErrorLabel.setText("This item has already been returned to its owner.");
        }
    }

    @FXML
    protected void onSubmitClaim() {
        claimErrorLabel.setText("");
        Item item = session.getSelectedItem();
        if (item == null) {
            return;
        }
        try {
            if (item.getStatus() == ItemStatus.RETURNED) {
                throw new InvalidClaimException("Cannot claim an item that is already returned.");
            }
            OwnershipClaim claim = new OwnershipClaim(
                    item.getId(),
                    session.getCurrentUser(),
                    proofArea.getText(),
                    contactNoteField.getText()
            );
            NetworkClient client = session.getNetworkClient();
            if (client == null || !client.isConnected()) {
                claimErrorLabel.setText("Disconnected from server.");
                return;
            }
            client.setOnClaimAccepted(() -> {
                setWaitingForAnswer(false);
                proofArea.clear();
                contactNoteField.clear();
                session.showAlert(Alert.AlertType.INFORMATION, "Claim Submitted",
                        "The server saved your claim. An admin will review it.");
            });
            client.setOnClaimRefused(reason -> {
                setWaitingForAnswer(false);
                claimErrorLabel.setText(reason);
            });
            setWaitingForAnswer(true);
            client.sendOwnershipClaim(item.getId(), claim);
        } catch (InvalidItemDataException | InvalidClaimException ex) {
            claimErrorLabel.setText(ex.getMessage());
        }
    }

    private void setWaitingForAnswer(boolean waiting) {
        waitingForAnswer = waiting;
        submitClaimButton.setDisable(waiting);
    }

    @FXML
    protected void onApproveClaim() {
        Item item = session.getSelectedItem();
        OwnershipClaim selected = claimsListView.getSelectionModel().getSelectedItem();
        if (item == null || selected == null) {
            return;
        }
        NetworkClient client = session.getNetworkClient();
        if (client != null && client.isConnected()) {
            client.sendApproveClaim(item.getId(), selected.getClaimId());
        }
    }

    @FXML
    protected void onBack() {
        session.navigateTo("dashboard-view.fxml",
                "Campus Lost & Found — " + session.getCurrentUser().getFullName(),
                1120, 720);
    }
}

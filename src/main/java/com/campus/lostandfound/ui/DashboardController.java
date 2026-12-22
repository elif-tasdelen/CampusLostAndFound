package com.campus.lostandfound.ui;

import com.campus.lostandfound.model.Item;
import com.campus.lostandfound.model.ItemCategory;
import com.campus.lostandfound.model.ItemStatus;
import com.campus.lostandfound.model.User;
import com.campus.lostandfound.network.NetworkClient;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;

import java.util.Locale;

/**
 * Main dashboard controller handling live search, item detail inspection,
 * status updates, and real-time notifications.
 */
public class DashboardController {

    @FXML
    private Label userLabel;
    @FXML
    private Label connectionLabel;
    @FXML
    private Label totalCountLabel;
    @FXML
    private Label lostCountLabel;
    @FXML
    private Label foundCountLabel;
    @FXML
    private Label returnedCountLabel;

    @FXML
    private TextField searchField;
    @FXML
    private ComboBox<String> categoryFilterCombo;
    @FXML
    private ComboBox<String> statusFilterCombo;

    @FXML
    private TableView<Item> itemsTable;
    @FXML
    private TableColumn<Item, String> colId;
    @FXML
    private TableColumn<Item, String> colType;
    @FXML
    private TableColumn<Item, String> colName;
    @FXML
    private TableColumn<Item, String> colCategory;
    @FXML
    private TableColumn<Item, String> colLocation;
    @FXML
    private TableColumn<Item, String> colStatus;
    @FXML
    private TableColumn<Item, String> colDate;

    @FXML
    private Label detailTitleLabel;
    @FXML
    private Label detailTypeStatusLabel;
    @FXML
    private Label detailLocationLabel;
    @FXML
    private Label detailReporterLabel;
    @FXML
    private Label detailSpecificLabel;
    @FXML
    private TextArea detailDescriptionArea;
    @FXML
    private Label detailClaimsLabel;
    @FXML
    private ComboBox<ItemStatus> updateStatusCombo;
    @FXML
    private Button updateStatusButton;
    @FXML
    private Button openClaimButton;
    @FXML
    private ListView<String> notificationListView;

    private final AppSession session = AppSession.getInstance();
    private FilteredList<Item> filteredItems;

    @FXML
    public void initialize() {
        User current = session.getCurrentUser();
        if (current != null) {
            userLabel.setText("Logged in as: " + current.getFullName()
                    + " (" + current.getStudentOrStaffId() + " | " + current.getDepartment() + ")");
        }
        updateConnectionBadge();

        setupFilters();
        setupTable();

        notificationListView.setItems(session.getNotifications());
        updateStatusCombo.getItems().setAll(ItemStatus.values());

        session.setOnItemsChanged(() -> {
            updateKpiCounts();
            if (session.getSelectedItem() != null) {
                itemsTable.getSelectionModel().select(session.getSelectedItem());
                showItemDetails(session.getSelectedItem());
            } else {
                clearDetails();
            }
        });

        updateKpiCounts();
        if (session.getSelectedItem() != null) {
            itemsTable.getSelectionModel().select(session.getSelectedItem());
            showItemDetails(session.getSelectedItem());
        } else {
            clearDetails();
        }
    }

    private void setupFilters() {
        categoryFilterCombo.getItems().add("All Categories");
        for (ItemCategory cat : ItemCategory.values()) {
            categoryFilterCombo.getItems().add(cat.getDisplayName());
        }
        categoryFilterCombo.getSelectionModel().selectFirst();

        statusFilterCombo.getItems().add("All Statuses");
        for (ItemStatus st : ItemStatus.values()) {
            statusFilterCombo.getItems().add(st.getDisplayName());
        }
        statusFilterCombo.getSelectionModel().selectFirst();

        filteredItems = new FilteredList<>(session.getItems(), item -> true);

        searchField.textProperty().addListener((obs, oldV, newV) -> applyFilter());
        categoryFilterCombo.valueProperty().addListener((obs, oldV, newV) -> applyFilter());
        statusFilterCombo.valueProperty().addListener((obs, oldV, newV) -> applyFilter());
    }

    private void setupTable() {
        colId.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getId()));
        colType.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getReportType()));
        colName.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getName()));
        colCategory.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getCategory().getDisplayName()));
        colLocation.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getLocation()));
        colStatus.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getStatus().getDisplayName()));
        colDate.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getFormattedReportedAt()));

        itemsTable.setItems(filteredItems);
        itemsTable.getSelectionModel().selectedItemProperty().addListener((obs, oldItem, newItem) -> {
            session.setSelectedItem(newItem);
            if (newItem != null) {
                showItemDetails(newItem);
            } else {
                clearDetails();
            }
        });
    }

    private void applyFilter() {
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        String selectedCategory = categoryFilterCombo.getValue();
        String selectedStatus = statusFilterCombo.getValue();

        filteredItems.setPredicate(item -> {
            boolean matchesQuery = query.isEmpty()
                    || item.getName().toLowerCase(Locale.ROOT).contains(query)
                    || item.getDescription().toLowerCase(Locale.ROOT).contains(query)
                    || item.getLocation().toLowerCase(Locale.ROOT).contains(query);

            boolean matchesCategory = selectedCategory == null
                    || "All Categories".equals(selectedCategory)
                    || item.getCategory().getDisplayName().equals(selectedCategory);

            boolean matchesStatus = selectedStatus == null
                    || "All Statuses".equals(selectedStatus)
                    || item.getStatus().getDisplayName().equals(selectedStatus);

            return matchesQuery && matchesCategory && matchesStatus;
        });
    }

    private void showItemDetails(Item item) {
        detailTitleLabel.setText(item.getName() + "  [" + item.getId() + "]");
        detailTypeStatusLabel.setText("Type: " + item.getReportType()
                + "  |  Category: " + item.getCategory().getDisplayName()
                + "  |  Status: " + item.getStatus().getDisplayName());
        detailLocationLabel.setText("Campus Location: " + item.getLocation());
        detailReporterLabel.setText("Reported By: " + item.getReporter().getFullName()
                + " (" + item.getReporter().getEmail() + ") at " + item.getFormattedReportedAt());
        detailSpecificLabel.setText(item.getSpecificDetails());
        detailDescriptionArea.setText(item.getDescription());
        detailClaimsLabel.setText("Ownership Claims Submitted: " + item.getClaims().size());

        updateStatusCombo.setValue(item.getStatus());
        // Durum guncelleme yalnizca admin hesabina acik
        boolean admin = session.getCurrentUser() != null && session.getCurrentUser().isAdmin();
        updateStatusButton.setDisable(!admin);
        updateStatusCombo.setDisable(!admin);
        openClaimButton.setDisable(false);
    }

    private void clearDetails() {
        detailTitleLabel.setText("Select an item to view details");
        detailTypeStatusLabel.setText("-");
        detailLocationLabel.setText("Campus Location: -");
        detailReporterLabel.setText("Reported By: -");
        detailSpecificLabel.setText("-");
        detailDescriptionArea.clear();
        detailClaimsLabel.setText("Ownership Claims Submitted: 0");
        updateStatusButton.setDisable(true);
        openClaimButton.setDisable(true);
    }

    private void updateKpiCounts() {
        int total = session.getItems().size();
        long lost = session.getItems().stream().filter(i -> i.getStatus() == ItemStatus.LOST).count();
        long found = session.getItems().stream().filter(i -> i.getStatus() == ItemStatus.FOUND).count();
        long returned = session.getItems().stream().filter(i -> i.getStatus() == ItemStatus.RETURNED).count();

        totalCountLabel.setText(String.valueOf(total));
        lostCountLabel.setText(String.valueOf(lost));
        foundCountLabel.setText(String.valueOf(found));
        returnedCountLabel.setText(String.valueOf(returned));
    }

    private void updateConnectionBadge() {
        NetworkClient client = session.getNetworkClient();
        if (client != null && client.isConnected()) {
            connectionLabel.setText("Server: Connected");
            connectionLabel.setStyle("-fx-text-fill: #86efac; -fx-font-weight: bold;");
        } else {
            connectionLabel.setText("Server: Disconnected");
            connectionLabel.setStyle("-fx-text-fill: #fca5a5; -fx-font-weight: bold;");
        }
    }

    @FXML
    protected void onClearFilters() {
        searchField.clear();
        categoryFilterCombo.getSelectionModel().selectFirst();
        statusFilterCombo.getSelectionModel().selectFirst();
    }

    @FXML
    protected void onUpdateStatus() {
        if (session.getCurrentUser() == null || !session.getCurrentUser().isAdmin()) {
            session.showAlert(Alert.AlertType.WARNING, "No Permission",
                    "Only the admin account can change item status.");
            return;
        }
        Item selected = itemsTable.getSelectionModel().getSelectedItem();
        ItemStatus nextStatus = updateStatusCombo.getValue();
        if (selected == null || nextStatus == null) {
            return;
        }
        if (selected.getStatus() == nextStatus) {
            session.showAlert(Alert.AlertType.INFORMATION, "No Change",
                    "Item status is already set to " + nextStatus.getDisplayName() + ".");
            return;
        }
        NetworkClient client = session.getNetworkClient();
        if (client != null && client.isConnected()) {
            client.sendStatusUpdate(selected.getId(), nextStatus);
        } else {
            session.showAlert(Alert.AlertType.ERROR, "Disconnected", "Cannot update status while disconnected.");
        }
    }

    @FXML
    protected void onOpenReportScreen() {
        session.navigateTo("report-item-view.fxml", "Report Lost / Register Found Item", 760, 620);
    }

    @FXML
    protected void onOpenClaimScreen() {
        Item selected = itemsTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            session.showAlert(Alert.AlertType.WARNING, "No Item Selected", "Please select an item first.");
            return;
        }
        session.setSelectedItem(selected);
        session.navigateTo("claim-view.fxml", "Ownership Claims — " + selected.getName(), 840, 640);
    }

    @FXML
    protected void onOpenAnalyticsScreen() {
        session.navigateTo("analytics-view.fxml", "Campus Lost & Found — Analytics", 960, 640);
    }

    @FXML
    protected void onSyncRefresh() {
        updateConnectionBadge();
        NetworkClient client = session.getNetworkClient();
        if (client != null && client.isConnected()) {
            client.requestSyncAll();
        }
    }

    @FXML
    protected void onLogout() {
        session.shutdown();
        session.getItems().clear();
        session.getNotifications().clear();
        session.setSelectedItem(null);
        session.navigateTo("login-view.fxml", "Campus Lost & Found — Sign In", 640, 560);
    }
}

package com.campus.lostandfound.ui;

import com.campus.lostandfound.exception.InvalidItemDataException;
import com.campus.lostandfound.model.User;
import com.campus.lostandfound.network.LostAndFoundServer;
import com.campus.lostandfound.network.NetworkClient;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Controller for the campus user sign-in and server connection screen.
 */
public class LoginController {

    @FXML
    private TextField fullNameField;
    @FXML
    private TextField studentIdField;
    @FXML
    private TextField emailField;
    @FXML
    private TextField departmentField;
    @FXML
    private TextField hostField;
    @FXML
    private TextField portField;
    @FXML
    private CheckBox autoStartServerCheck;
    @FXML
    private Label errorLabel;
    @FXML
    private Button connectButton;

    @FXML
    public void initialize() {
        onFillStudentOne();
    }

    @FXML
    protected void onFillStudentOne() {
        fullNameField.setText("Ayşe Yılmaz");
        studentIdField.setText("22010401");
        emailField.setText("ayse.yilmaz@baskent.edu.tr");
        departmentField.setText("Computer Engineering");
    }

    @FXML
    protected void onFillStudentTwo() {
        fullNameField.setText("Mehmet Demir");
        studentIdField.setText("22010455");
        emailField.setText("mehmet.demir@baskent.edu.tr");
        departmentField.setText("Electrical Engineering");
    }

    @FXML
    protected void onFillSecurity() {
        fullNameField.setText("Kampüs Güvenlik");
        studentIdField.setText("SEC-01");
        emailField.setText("guvenlik@baskent.edu.tr");
        departmentField.setText("Campus Security");
    }

    @FXML
    protected void onConnectClick() {
        errorLabel.setText("");
        try {
            User user = new User(
                    fullNameField.getText(),
                    studentIdField.getText(),
                    emailField.getText(),
                    departmentField.getText()
            );
            String host = hostField.getText() == null ? "localhost" : hostField.getText().trim();
            int port = Integer.parseInt(portField.getText().trim());
            boolean autoStart = autoStartServerCheck.isSelected();

            connectButton.setDisable(true);
            connectButton.setText("Connecting...");

            // Perform socket connection in a background thread so UI stays responsive
            Thread connectThread = new Thread(() -> connectInBackground(user, host, port, autoStart), "Login-Connector");
            connectThread.setDaemon(true);
            connectThread.start();

        } catch (InvalidItemDataException ex) {
            errorLabel.setText(ex.getMessage());
        } catch (NumberFormatException ex) {
            errorLabel.setText("Server port must be a valid number (e.g., 5555).");
        }
    }

    private void connectInBackground(User user, String host, int port, boolean autoStart) {
        AppSession session = AppSession.getInstance();
        session.setCurrentUser(user);

        NetworkClient client = createConfiguredClient(host, port, user.getFullName());
        try {
            client.connect();
        } catch (IOException firstFailure) {
            if (autoStart && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host))) {
                try {
                    LostAndFoundServer server = new LostAndFoundServer(port, Path.of("data", "campus_items.dat"));
                    server.start();
                    session.setEmbeddedServer(server);
                    client = createConfiguredClient(host, port, user.getFullName());
                    client.connect();
                } catch (IOException secondFailure) {
                    Platform.runLater(() -> {
                        connectButton.setDisable(false);
                        connectButton.setText("Connect & Enter System");
                        errorLabel.setText("Connection failed: " + secondFailure.getMessage());
                    });
                    return;
                }
            } else {
                Platform.runLater(() -> {
                    connectButton.setDisable(false);
                    connectButton.setText("Connect & Enter System");
                    errorLabel.setText("Could not connect to " + host + ":" + port + " (" + firstFailure.getMessage() + ")");
                });
                return;
            }
        }

        session.setNetworkClient(client);
        Platform.runLater(() -> session.navigateTo(
                "dashboard-view.fxml",
                "Campus Lost & Found — " + user.getFullName(),
                1120,
                720
        ));
    }

    private NetworkClient createConfiguredClient(String host, int port, String clientName) {
        AppSession session = AppSession.getInstance();
        NetworkClient client = new NetworkClient(host, port, clientName);

        client.setOnAllItemsReceived(session::replaceAllItems);
        client.setOnItemAdded(session::upsertItem);
        client.setOnItemUpdated(session::upsertItem);
        client.setOnNotification(session::addNotification);
        client.setOnError(err -> session.addNotification("ERROR: " + err));
        client.setOnDisconnected(() -> session.addNotification("Disconnected from server."));
        return client;
    }
}

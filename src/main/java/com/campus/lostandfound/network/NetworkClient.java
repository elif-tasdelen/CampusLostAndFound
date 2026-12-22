package com.campus.lostandfound.network;

import com.campus.lostandfound.model.Item;
import com.campus.lostandfound.model.ItemStatus;
import com.campus.lostandfound.model.OwnershipClaim;
import javafx.application.Platform;

import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.net.SocketException;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Multi-threaded TCP client managing server communication, background message listening,
 * and background notification processing for the JavaFX UI.
 */
public class NetworkClient {
    private static final Logger LOGGER = Logger.getLogger(NetworkClient.class.getName());

    private final String host;
    private final int port;
    private final String clientName;

    private Socket socket;
    private ObjectOutputStream outputStream;
    private ObjectInputStream inputStream;
    private volatile boolean connected = false;

    private final ExecutorService senderExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService notificationWorker = Executors.newSingleThreadExecutor();
    private final BlockingQueue<String> notificationQueue = new LinkedBlockingQueue<>();
    private Thread listenerThread;

    private Consumer<List<Item>> onAllItemsReceived;
    private Consumer<Item> onItemAdded;
    private Consumer<Item> onItemUpdated;
    private Consumer<String> onNotification;
    private Consumer<String> onError;
    private Runnable onDisconnected;

    public NetworkClient(String host, int port, String clientName) {
        this.host = host;
        this.port = port;
        this.clientName = clientName;
    }

    public void setOnAllItemsReceived(Consumer<List<Item>> callback) {
        this.onAllItemsReceived = callback;
    }

    public void setOnItemAdded(Consumer<Item> callback) {
        this.onItemAdded = callback;
    }

    public void setOnItemUpdated(Consumer<Item> callback) {
        this.onItemUpdated = callback;
    }

    public void setOnNotification(Consumer<String> callback) {
        this.onNotification = callback;
    }

    public void setOnError(Consumer<String> callback) {
        this.onError = callback;
    }

    public void setOnDisconnected(Runnable callback) {
        this.onDisconnected = callback;
    }

    public void connect() throws IOException {
        socket = new Socket(host, port);
        outputStream = new ObjectOutputStream(socket.getOutputStream());
        outputStream.flush();
        inputStream = new ObjectInputStream(socket.getInputStream());
        connected = true;

        // Background thread 1: Socket listener reading incoming broadcasts
        listenerThread = new Thread(this::listenLoop, "Client-Socket-Listener");
        listenerThread.setDaemon(true);
        listenerThread.start();

        // Background thread 2: Notification processor delivering alerts safely to JavaFX UI
        notificationWorker.submit(this::processNotificationsLoop);
    }

    private void listenLoop() {
        try {
            while (connected && !socket.isClosed()) {
                Object obj = inputStream.readObject();
                if (obj instanceof NetworkMessage msg) {
                    handleServerMessage(msg);
                }
            }
        } catch (EOFException | SocketException e) {
            LOGGER.info("Disconnected from server.");
        } catch (IOException | ClassNotFoundException e) {
            LOGGER.log(Level.WARNING, "Network listener error.", e);
        } finally {
            connected = false;
            if (onDisconnected != null) {
                Platform.runLater(onDisconnected);
            }
        }
    }

    private void processNotificationsLoop() {
        while (connected || !notificationQueue.isEmpty()) {
            try {
                String notice = notificationQueue.take();
                if (onNotification != null) {
                    Platform.runLater(() -> onNotification.accept(notice));
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void handleServerMessage(NetworkMessage msg) {
        switch (msg.getType()) {
            case ALL_ITEMS_RESPONSE -> {
                if (onAllItemsReceived != null && msg.getItems() != null) {
                    Platform.runLater(() -> onAllItemsReceived.accept(msg.getItems()));
                }
            }
            case ITEM_ADDED -> {
                if (onItemAdded != null && msg.getItem() != null) {
                    Platform.runLater(() -> onItemAdded.accept(msg.getItem()));
                }
                if (msg.getMessage() != null) {
                    notificationQueue.offer(msg.getMessage());
                }
            }
            case ITEM_UPDATED -> {
                if (onItemUpdated != null && msg.getItem() != null) {
                    Platform.runLater(() -> onItemUpdated.accept(msg.getItem()));
                }
                if (msg.getMessage() != null) {
                    notificationQueue.offer(msg.getMessage());
                }
            }
            case NOTIFICATION -> {
                if (msg.getMessage() != null) {
                    notificationQueue.offer(msg.getMessage());
                }
            }
            case ERROR -> {
                if (onError != null && msg.getMessage() != null) {
                    Platform.runLater(() -> onError.accept(msg.getMessage()));
                }
            }
            default -> {
            }
        }
    }

    public void requestSyncAll() {
        sendAsync(NetworkMessage.syncAll(clientName));
    }

    public void sendNewItem(Item item) {
        sendAsync(NetworkMessage.reportItem(clientName, item));
    }

    public void sendStatusUpdate(String itemId, ItemStatus newStatus) {
        sendAsync(NetworkMessage.updateStatus(clientName, itemId, newStatus));
    }

    public void sendOwnershipClaim(String itemId, OwnershipClaim claim) {
        sendAsync(NetworkMessage.submitClaim(clientName, itemId, claim));
    }

    public void sendApproveClaim(String itemId, String claimId) {
        sendAsync(NetworkMessage.approveClaim(clientName, itemId, claimId));
    }

    private void sendAsync(NetworkMessage msg) {
        if (!connected) {
            if (onError != null) {
                Platform.runLater(() -> onError.accept("Not connected to server."));
            }
            return;
        }
        senderExecutor.submit(() -> {
            synchronized (this) {
                try {
                    outputStream.reset();
                    outputStream.writeObject(msg);
                    outputStream.flush();
                } catch (IOException e) {
                    LOGGER.log(Level.WARNING, "Failed to send request to server.", e);
                    if (onError != null) {
                        Platform.runLater(() -> onError.accept("Failed to send data: " + e.getMessage()));
                    }
                }
            }
        });
    }

    public boolean isConnected() {
        return connected;
    }

    public void disconnect() {
        connected = false;
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
        senderExecutor.shutdownNow();
        notificationWorker.shutdownNow();
    }
}

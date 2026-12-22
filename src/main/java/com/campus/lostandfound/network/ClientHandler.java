package com.campus.lostandfound.network;

import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.net.SocketException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Handles socket I/O for a single connected client on its own worker thread.
 */
public class ClientHandler implements Runnable {
    private static final Logger LOGGER = Logger.getLogger(ClientHandler.class.getName());

    private final Socket socket;
    private final LostAndFoundServer server;
    private final ObjectOutputStream outputStream;
    private final ObjectInputStream inputStream;
    private volatile boolean active = true;

    public ClientHandler(Socket socket, LostAndFoundServer server) throws IOException {
        this.socket = socket;
        this.server = server;
        // Always construct and flush ObjectOutputStream before ObjectInputStream to avoid header deadlock.
        this.outputStream = new ObjectOutputStream(socket.getOutputStream());
        this.outputStream.flush();
        this.inputStream = new ObjectInputStream(socket.getInputStream());
    }

    @Override
    public void run() {
        try {
            // Send current catalog immediately upon connection
            sendMessage(NetworkMessage.allItemsResponse(server.getAllItems()));
            sendMessage(NetworkMessage.notification("Connected to Campus Lost & Found Server."));

            while (active && !socket.isClosed()) {
                Object obj = inputStream.readObject();
                if (obj instanceof NetworkMessage message) {
                    server.enqueueClientRequest(this, message);
                }
            }
        } catch (EOFException | SocketException e) {
            LOGGER.info("Client disconnected: " + socket.getRemoteSocketAddress());
        } catch (IOException | ClassNotFoundException e) {
            LOGGER.log(Level.WARNING, "Error reading from client " + socket.getRemoteSocketAddress(), e);
        } finally {
            close();
            server.removeClient(this);
        }
    }

    /**
     * Thread-safe serialized send; resets object cache so updated items/claims are transmitted cleanly.
     */
    public synchronized void sendMessage(NetworkMessage message) {
        if (!active || socket.isClosed()) {
            return;
        }
        try {
            outputStream.reset();
            outputStream.writeObject(message);
            outputStream.flush();
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Failed to send message to client, closing connection.", e);
            close();
            server.removeClient(this);
        }
    }

    public boolean isActive() {
        return active && !socket.isClosed();
    }

    public void close() {
        active = false;
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }
}

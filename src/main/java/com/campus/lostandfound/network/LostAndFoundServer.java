package com.campus.lostandfound.network;

import com.campus.lostandfound.model.Item;
import com.campus.lostandfound.service.MatchDetectorService;
import com.campus.lostandfound.storage.FileItemRepository;
import com.campus.lostandfound.storage.ItemRepository;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Multi-threaded TCP server coordinating shared lost &amp; found items,
 * background report/match processing, and real-time broadcasts across clients.
 */
public class LostAndFoundServer {
    private static final Logger LOGGER = Logger.getLogger(LostAndFoundServer.class.getName());
    public static final int DEFAULT_PORT = 5555;

    private final int port;
    private final ItemRepository repository;
    private final MatchDetectorService matchDetector = new MatchDetectorService();
    private final CopyOnWriteArrayList<ClientHandler> clients = new CopyOnWriteArrayList<>();
    private final BlockingQueue<ServerTask> taskQueue = new LinkedBlockingQueue<>();

    private final ExecutorService clientExecutor = Executors.newCachedThreadPool();
    private final ExecutorService processorExecutor = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService maintenanceExecutor = Executors.newSingleThreadScheduledExecutor();

    private ServerSocket serverSocket;
    private Thread acceptorThread;
    private volatile boolean running = false;

    private record ServerTask(ClientHandler source, NetworkMessage message) {
    }

    public LostAndFoundServer(int port, Path storageFile) {
        this.port = port;
        this.repository = new FileItemRepository(storageFile);
    }

    public synchronized void start() throws IOException {
        if (running) {
            return;
        }
        serverSocket = new ServerSocket(port);
        running = true;

        // 1. Background processor thread for handling reports, claims, and match notifications
        processorExecutor.submit(this::processTaskLoop);

        // 2. Scheduled background thread for periodic persistence and dead client cleanup
        maintenanceExecutor.scheduleAtFixedRate(this::runMaintenance, 30, 30, TimeUnit.SECONDS);

        // 3. Socket acceptor thread for incoming client connections
        acceptorThread = new Thread(this::acceptLoop, "Server-Acceptor");
        acceptorThread.setDaemon(true);
        acceptorThread.start();

        LOGGER.info("Campus Lost & Found Server started on port " + port);
    }

    private void acceptLoop() {
        while (running && serverSocket != null && !serverSocket.isClosed()) {
            try {
                Socket clientSocket = serverSocket.accept();
                ClientHandler handler = new ClientHandler(clientSocket, this);
                clients.add(handler);
                clientExecutor.submit(handler);
                LOGGER.info("Accepted client: " + clientSocket.getRemoteSocketAddress()
                        + " (Total clients: " + clients.size() + ")");
            } catch (IOException e) {
                if (running) {
                    LOGGER.log(Level.WARNING, "Error accepting client connection.", e);
                }
            }
        }
    }

    public void enqueueClientRequest(ClientHandler source, NetworkMessage message) {
        if (message != null) {
            taskQueue.offer(new ServerTask(source, message));
        }
    }

    private void processTaskLoop() {
        while (running) {
            try {
                ServerTask task = taskQueue.take();
                handleTask(task.source(), task.message());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                LOGGER.log(Level.SEVERE, "Unexpected error in server task processor.", e);
            }
        }
    }

    private void handleTask(ClientHandler source, NetworkMessage msg) {
        try {
            switch (msg.getType()) {
                case SYNC_ALL -> source.sendMessage(NetworkMessage.allItemsResponse(repository.findAll()));

                case REPORT_ITEM -> {
                    Item newItem = msg.getItem();
                    repository.save(newItem);
                    String notice = String.format("New %s report: %s (%s) by %s",
                            newItem.getReportType(),
                            newItem.getName(),
                            newItem.getLocation(),
                            newItem.getReporter().getFullName());
                    broadcast(NetworkMessage.itemBroadcast(MessageType.ITEM_ADDED, newItem, notice));

                    // Background smart match check between LOST and FOUND reports
                    List<Item> matches = matchDetector.findPotentialMatches(newItem, repository.findAll());
                    for (Item match : matches) {
                        String matchNotice = String.format(
                                "Potential Match Alert: '%s' (%s) may match '%s' (%s at %s)!",
                                newItem.getName(), newItem.getReportType(),
                                match.getName(), match.getReportType(), match.getLocation()
                        );
                        broadcast(NetworkMessage.notification(matchNotice));
                    }
                }

                case UPDATE_STATUS -> {
                    Item updated = repository.updateStatus(msg.getItemId(), msg.getStatus());
                    String notice = String.format("Status updated: '%s' is now %s (by %s)",
                            updated.getName(),
                            updated.getStatus().getDisplayName(),
                            msg.getSenderName() != null ? msg.getSenderName() : "User");
                    broadcast(NetworkMessage.itemBroadcast(MessageType.ITEM_UPDATED, updated, notice));
                }

                case SUBMIT_CLAIM -> {
                    Item updated = repository.addClaim(msg.getItemId(), msg.getClaim());
                    String notice = String.format("New ownership claim on '%s' by %s",
                            updated.getName(),
                            msg.getClaim().getClaimant().getFullName());
                    broadcast(NetworkMessage.itemBroadcast(MessageType.ITEM_UPDATED, updated, notice));
                }

                case APPROVE_CLAIM -> {
                    Item updated = repository.approveClaim(msg.getItemId(), msg.getClaimId());
                    String notice = String.format("Ownership claim approved! '%s' marked as Returned.",
                            updated.getName());
                    broadcast(NetworkMessage.itemBroadcast(MessageType.ITEM_UPDATED, updated, notice));
                }

                default -> source.sendMessage(NetworkMessage.error("Unsupported request type: " + msg.getType()));
            }
        } catch (RuntimeException ex) {
            source.sendMessage(NetworkMessage.error(ex.getMessage()));
        }
    }

    private void runMaintenance() {
        try {
            clients.removeIf(c -> !c.isActive());
            repository.persist();
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Background maintenance error.", e);
        }
    }

    public List<Item> getAllItems() {
        return repository.findAll();
    }

    public void broadcast(NetworkMessage message) {
        for (ClientHandler client : clients) {
            client.sendMessage(message);
        }
    }

    public void removeClient(ClientHandler handler) {
        clients.remove(handler);
    }

    public int getConnectedClientCount() {
        return clients.size();
    }

    public boolean isRunning() {
        return running;
    }

    public synchronized void stop() {
        running = false;
        repository.persist();
        for (ClientHandler client : clients) {
            client.close();
        }
        clients.clear();
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
        }
        clientExecutor.shutdownNow();
        processorExecutor.shutdownNow();
        maintenanceExecutor.shutdownNow();
    }
}

# Campus Lost and Found System (CSE/BIL343)

Maven + JDK 21 + JavaFX 21 client-server application implementing the **Campus Lost and Found System**.

## Architecture & Rubric Mapping

### 1. Object-Oriented Programming (`model/` & `exception/`)
- **Interface:** `Reportable` (`getId`, `getReporter`, `getReportedAt`, `getReportType`, `getReportSummary`, `validateReport`)
- **Abstract Class:** `Item` (implements `Reportable`, `Serializable`; defines abstract `getSpecificDetails()`)
- **Inheritance & Polymorphism:** `LostItem` and `FoundItem` extend `Item` with subclass-specific fields (`lastSeenTime`, `rewardNote` vs `storageLocation`, `handedToSecurity`)
- **Domain Entities & Enums:** `User`, `OwnershipClaim`, `ItemCategory`, `ItemStatus` (`LOST`, `FOUND`, `RETURNED`), `ClaimStatus` (`PENDING`, `APPROVED`, `REJECTED`)
- **Custom Exceptions & Validation:** `InvalidItemDataException`, `ItemNotFoundException`, `InvalidClaimException`

### 2. Graphical User Interface (`ui/` & `resources/.../*.fxml`)
Multiple JavaFX screens with CSS styling (`styles.css`):
1. `login-view.fxml` (`LoginController`) — User profile login, demo presets, server host/port, optional embedded server start
2. `dashboard-view.fxml` (`DashboardController`) — Live item table, search by name/description/location, category & status filters, details panel, status updates, live notification feed
3. `report-item-view.fxml` (`ReportItemController`) — Report `LostItem` or register `FoundItem` with dynamic polymorphic fields
4. `claim-view.fxml` (`ClaimController`) — Submit ownership claims with proof and approve claims (automatically marks item `RETURNED`)
5. `analytics-view.fxml` (`AnalyticsController`) — Data visualization (`PieChart` by status, `BarChart` by category)

### 3. Networking (`network/`)
- TCP Client-Server architecture (`LostAndFoundServer`, `ClientHandler`, `NetworkClient`, `NetworkMessage`, `MessageType`)
- Broadcasts new reports, status changes, and ownership claims in real time across all connected clients

### 4. Multithreading (`network/` & `service/`)
- **Server:**
  - `Server-Acceptor` thread accepting client sockets into a cached thread pool (`ExecutorService`)
  - Background task processor (`BlockingQueue<ServerTask>`) executing repository writes and running `MatchDetectorService` to broadcast potential `LOST` ↔ `FOUND` match notifications
  - `ScheduledExecutorService` running periodic background persistence and connection cleanup
- **Client:**
  - `Client-Socket-Listener` daemon thread listening for server broadcasts
  - Background notification worker (`BlockingQueue<String>` + `ExecutorService`) dispatching UI updates via `Platform.runLater(...)`
  - Async request sender (`ExecutorService`) keeping the JavaFX Application Thread responsive

### 5. Persistent Data Storage (`storage/`)
- `ItemRepository` & `FileItemRepository` using `ReentrantReadWriteLock` and atomic file writes to `data/campus_items.dat` (pre-seeded with initial campus items on first run).

## Running in IntelliJ IDEA (Demo with Multiple Clients)

1. Clone the repository and open the `CampusLostAndFound` folder via **File → Open...** and ensure **Project SDK** is **JDK 21**.
2. Reload Maven dependencies (**Maven tool window → Reload All Maven Projects**).
3. **Option A (Multi-client live demo):**
   - Run `ServerMain.java` first to start the server on port `5555`.
   - Run `Launcher.java` twice (or enable *Allow multiple instances* in IntelliJ Run Configuration) to open two separate client windows (e.g., *Ayşe* and *Mehmet*) and watch real-time broadcasts and match notifications!
4. **Option B (Single-click demo):**
   - Run `Launcher.java` directly with *"Start embedded local server automatically"* checked on the login screen.

## Contributing

Team workflow (in Turkish): [CONTRIBUTING.md](CONTRIBUTING.md)

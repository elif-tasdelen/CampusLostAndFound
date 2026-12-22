# Campus Lost and Found System (CSE/BIL343)

Maven + JDK 21 + JavaFX 21 client-server application implementing the **Campus Lost and Found System**.

## Architecture & Rubric Mapping

### 1. Object-Oriented Programming (`model/` & `exception/`)
- **Interface:** `Reportable` (`getId`, `getReporter`, `getReportedAt`, `getReportType`, `getReportSummary`, `validateReport`)
- **Abstract Class:** `Item` (implements `Reportable`, `Serializable`; defines abstract `getSpecificDetails()`)
- **Inheritance & Polymorphism:** `LostItem` and `FoundItem` extend `Item` with subclass-specific fields (`lastSeenTime`, `rewardNote` vs `storageLocation`, `handedToSecurity`)
- **Domain Entities & Enums:** `User`, `UserAccount`, `OwnershipClaim`, `UserRole` (`STUDENT`, `ADMIN`), `ItemCategory`, `ItemStatus` (`LOST`, `FOUND`, `RETURNED`), `ClaimStatus` (`PENDING`, `APPROVED`, `REJECTED`)
- **Custom Exceptions & Validation:** `InvalidItemDataException`, `ItemNotFoundException`, `InvalidClaimException`, `UnauthorizedActionException`

### 2. Graphical User Interface (`ui/` & `resources/.../*.fxml`)
Multiple JavaFX screens with CSS styling (`styles.css`):
1. `login-view.fxml` (`LoginController`) — User profile login, demo presets, server host/port
2. `dashboard-view.fxml` (`DashboardController`) — Live item table, search by name/description/location, category & status filters, details panel, status updates, live notification feed
3. `report-item-view.fxml` (`ReportItemController`) — Report `LostItem` or register `FoundItem` with dynamic polymorphic fields
4. `claim-view.fxml` (`ClaimController`) — Submit ownership claims with proof and approve claims (automatically marks item `RETURNED`)
5. `analytics-view.fxml` (`AnalyticsController`) — Data visualization (`PieChart` by status, `BarChart` by category)

### 3. Networking (`network/`)
- TCP Client-Server architecture (`LostAndFoundServer`, `ClientHandler`, `NetworkClient`, `NetworkMessage`, `MessageType`)
- Broadcasts new reports and status changes in real time to all logged-in clients
- The server checks the login and the user's role. Only an admin can approve or reject claims and change an item's status
- Proof and contact notes of a claim are sent only to admins and to the person who made the claim
- Message types and `NetworkClient` usage (in Turkish): [docs/SERVER_PROTOCOL.md](docs/SERVER_PROTOCOL.md)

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
- `UserRepository` & `FileUserRepository` keep the accounts in `data/users.dat`. Passwords are stored as salted `PBKDF2WithHmacSHA256` hashes (`PasswordHasher`).

## Running in IntelliJ IDEA

The server is a separate program and must be running before anyone logs in.

1. Clone the repository, then open the folder you cloned it into with **File → Open...**. Set **Project SDK** to **JDK 21** or newer.
2. Load the dependencies: **Maven tool window → Reload All Maven Projects**.
3. Start the server: run `ServerMain.java`. The console shows `running on port 5555`.
4. Allow several client windows: **Run → Edit Configurations... → Launcher → Modify options → Allow multiple instances** (run `Launcher.java` once if it is not in the list).
5. Run `Launcher.java` once for each user and log in with a different demo account in each window.
6. To stop the server, type `exit` in its console. Closing a client window does not stop the server.

> **Until the new login screen is merged:** the current login screen does not send a password, so the server does not let it in. Use `ServerConsoleTester.java` (in `src/test/java`) in place of `Launcher.java` in steps 4 and 5.

### Demo accounts

They are created in `data/users.dat` the first time the server starts.

| Student ID | Password | Name | Role |
|---|---|---|---|
| 22010401 | ayse123 | Ayşe Yılmaz | Student |
| 22010455 | mehmet123 | Mehmet Demir | Student |
| 22010512 | zeynep123 | Zeynep Kaya | Student |
| 22010623 | can123 | Can Arslan | Student |
| 22010734 | selin123 | Selin Şahin | Student |
| SEC-01 | admin123 | Kampüs Güvenlik | Admin (choose admin login) |

## Contributing

Team workflow (in Turkish): [CONTRIBUTING.md](CONTRIBUTING.md)

# Room Reservation Desktop Application

Local Java 17+ / Swing application with a Java TCP reservation service and MySQL persistence. The service is the trust boundary: it validates requests, applies role checks and reservation rules, then uses JDBC prepared statements. The desktop client uses Java serialization over `java.net` and performs network work away from Swing's event-dispatch thread.

## Requirements

- JDK 17 or newer and Maven 3.8+
- **MySQL Server** installed and running on this computer
- MySQL Workbench (optional client for running `database.sql`)
- VS Code with the Extension Pack for Java

Workbench is only a database client; it does not install or run MySQL Server. Oracle SQL Developer targets Oracle databases and cannot execute this MySQL schema. Install/start MySQL Server separately, then use Workbench (or the MySQL command-line client) to execute `database.sql`.

## Database configuration

1. In Workbench, connect to the local MySQL Server and run `database.sql`. It creates `reservationDB` and the three tables, plus sample rooms and placeholder users. Placeholder users have deliberately invalid password hashes and cannot sign in; register real test accounts in the application.
2. Create a least-privilege MySQL account for the app and grant it access to `reservationDB`. Do not use a production/root account.
3. Configure `DB_URL`, `DB_USER`, and `DB_PASSWORD` in the environment where the service runs. `DB_URL` defaults to the local `reservationDB` JDBC URL; the user and password must be supplied. `.env.example` documents the variables only and contains no credentials.

PowerShell example for the current terminal (replace the empty values locally; do not commit them):

```powershell
$env:DB_URL = "jdbc:mysql://localhost:3306/reservationDB?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:DB_USER = "<your-local-database-user>"
$env:DB_PASSWORD = "<your-local-database-password>"
```

In the service's environment, also set optional `SERVER_HOST` (default `127.0.0.1`) and `SERVER_PORT` (default `5000`). The service binds to loopback by default.

## Build and run

Open this folder in VS Code. Allow the Java extension to import the Maven project.

```sh
mvn clean package
```

Start the reservation service first:

```sh
mvn exec:java -Dexec.mainClass=local.roomreserve.server.ReservationServer
```

In another terminal, launch the Swing app:

```sh
mvn exec:java -Dexec.mainClass=local.roomreserve.client.DesktopClient
```

## Executable jars

The ready-to-run jars are in `dist`. Keep `dist\lib\mysql-connector-j-9.3.0.jar` beside them because the server manifest references that JDBC driver.

In the server terminal, set the database credentials locally and start the service:

```powershell
$env:DB_URL = "jdbc:mysql://localhost:3306/reservationDB?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:DB_USER = "<your-local-database-user>"
$env:DB_PASSWORD = "<your-local-database-password>"
java -jar .\dist\reservation-server.jar
```

In a second terminal, start the desktop client:

```powershell
$env:SERVER_HOST = "127.0.0.1"
$env:SERVER_PORT = "5000"
java -jar .\dist\reservation-client.jar
```

The matching launch configurations are in `.vscode/launch.json`. Register and sign in with an email address and password; the email is stored in the existing unique `Utilisateur.nom` field. New accounts are always regular users; an administrator must be promoted by a trusted database administrator by changing that account's `role` to `admin`. Never distribute a shared/default admin password.

The dashboard summarizes the signed-in user's reservations and room availability. The reservations table supports search, sorting, creation, and editing; users cancel their own reservations, while administrators can also delete them. The room list is visible to all users, with room management restricted to administrators. Optional exports are stored under `~/.room-reservation/exports`.

## Logs and reservation files

- The service appends timestamp, user, operation, and result records to `logs.txt` in its working directory. Authentication passwords are never logged.
- Use **Export CSV** to write the current reservation list under `~/.room-reservation/exports`.
- Use **Save binary** and **Load binary** in the reservations tab to serialize and read a `.bin` archive. Imported archives are displayed read-only and use a strict Java deserialization filter.

## Acceptance checks

The dependency-free smoke checks can be compiled with the installed JDK:

```powershell
$sources = Get-ChildItem src\main\java -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac --release 17 -encoding UTF-8 -d target\classes $sources
$tests = Get-ChildItem src\test\java -Recurse -Filter *.java | ForEach-Object { $_.FullName }
New-Item -ItemType Directory -Force target\test-classes | Out-Null
javac --release 17 -encoding UTF-8 -cp target\classes -d target\test-classes $tests
```

Run `LocalAcceptanceChecks files` from a temporary working directory to verify audit logging, CSV export, binary round-trip, and rejection of unsupported serialized classes. Start the server on a test port and run `LocalAcceptanceChecks concurrent-clients` with the same `SERVER_PORT` to verify three connected clients are handled simultaneously. Run `LocalAcceptanceChecks connection-loss` against an unused port to confirm the client surfaces connection failure.

With MySQL configured, also register a user, perform reservation create/read/update/cancel, and verify an administrator can delete a reservation and manage rooms. For the race test, have two clients submit overlapping reservations for the same room and date; exactly one should succeed, and the other should receive the unavailable-room message. Stop the service and refresh the client to verify the UI reports the lost connection without closing.

## Behavior and safety

- Active reservation statuses are `en_attente` and `approuvée`; both block overlapping reservations. User cancellation is a soft status change to `annulée`, not physical deletion. Administrators may update status or delete a reservation.
- Each TCP connection is handled by its own worker thread, with a limit of 24 simultaneous clients.
- Service-side checks enforce room availability, time ranges, ownership and roles. Reservation writes lock the corresponding `Salle` row in a database transaction before checking overlaps. Concurrent requests for overlapping times therefore serialize at MySQL: one commits, and the other receives an unavailable-room message.
- Passwords are stored as salted PBKDF2-HMAC-SHA256 hashes. Network serialization is limited to this application's request/response DTOs with object-input filters. Use only on a trusted local machine/network.
- JDBC, socket, and file resources are closed deterministically; passwords and database credentials are never logged or committed.

## Smoke check

With MySQL Server and the reservation service running, open the client, register a local account, sign in, and verify that the room list loads. Add rooms using an administrator account, then create and cancel a reservation from a regular account. Confirm that a second overlapping active reservation for the same room is rejected.

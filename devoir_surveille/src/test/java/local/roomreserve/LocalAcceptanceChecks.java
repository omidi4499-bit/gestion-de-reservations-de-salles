package local.roomreserve;

import local.roomreserve.client.ExportManager;
import local.roomreserve.client.ReservationArchive;
import local.roomreserve.client.ReservationClient;
import local.roomreserve.common.Reponse;
import local.roomreserve.common.Request;
import local.roomreserve.common.ReservationDto;
import local.roomreserve.logging.AuditLogger;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

public final class LocalAcceptanceChecks {
    private LocalAcceptanceChecks() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Choose files, concurrent-clients, or connection-loss.");
        switch (args[0]) {
            case "files" -> checkFiles();
            case "concurrent-clients" -> checkConcurrentClients();
            case "connection-loss" -> checkConnectionLoss();
            default -> throw new IllegalArgumentException("Unknown acceptance check: " + args[0]);
        }
    }

    private static void checkFiles() throws Exception {
        Path home = Files.createTempDirectory("room-reservation-files-");
        Path archive = Path.of("acceptance-reservations.bin");
        Path invalidArchive = Path.of("acceptance-invalid.bin");
        String oldHome = System.getProperty("user.home");
        ReservationDto sample = new ReservationDto();
        sample.id = 42;
        sample.userId = 7;
        sample.roomId = 3;
        sample.date = "2026-12-01";
        sample.startTime = "09:00:00";
        sample.endTime = "10:00:00";
        sample.reason = "acceptance";
        sample.status = "en_attente";
        sample.roomName = "Test room";
        try {
            ReservationArchive.save(archive, new ReservationDto[]{sample});
            ReservationDto[] loaded = ReservationArchive.load(archive);
            require(loaded.length == 1 && loaded[0].id == sample.id &&
                    loaded[0].roomName.equals(sample.roomName), "binary serialization round-trip");

            try (ObjectOutputStream output = new ObjectOutputStream(
                    new BufferedOutputStream(Files.newOutputStream(invalidArchive)))) {
                output.writeObject(new String[]{"not a reservation archive"});
            }
            boolean rejected = false;
            try {
                ReservationArchive.load(invalidArchive);
            } catch (IOException expected) {
                rejected = true;
            }
            require(rejected, "reject unsupported serialized classes");

            System.setProperty("user.home", home.toString());
            Path csv = ExportManager.exportReservations(new ReservationDto[]{sample});
            require(Files.readString(csv).contains("\"Test room\""), "CSV export contents");

            AuditLogger.record("acceptance-user", "file-test", "SUCCESS");
            require(Files.readString(Path.of("logs.txt")).contains("acceptance-user | file-test | SUCCESS"),
                    "audit log entry");
            System.out.println("PASS: binary save/load and filtering, CSV export, and audit log.");
        } finally {
            System.setProperty("user.home", oldHome);
            Files.deleteIfExists(archive);
            Files.deleteIfExists(invalidArchive);
            try (Stream<Path> paths = Files.walk(home)) {
                for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    private static void checkConcurrentClients() throws Exception {
        String host = environment("SERVER_HOST", "127.0.0.1");
        int port = Integer.parseInt(environment("SERVER_PORT", "5000"));
        int count = 3;
        ExecutorService clients = Executors.newFixedThreadPool(count);
        CountDownLatch connected = new CountDownLatch(count);
        CountDownLatch send = new CountDownLatch(1);
        List<Future<Reponse>> responses = new ArrayList<>();
        try {
            for (int i = 0; i < count; i++) {
                responses.add(clients.submit(() -> requestAfterAllClientsConnect(host, port, connected, send)));
            }
            require(connected.await(10, TimeUnit.SECONDS), "three simultaneous TCP client connections");
            send.countDown();
            for (Future<Reponse> result : responses) {
                Reponse response = result.get(10, TimeUnit.SECONDS);
                require(!response.success && "Unknown operation.".equals(response.message),
                        "server response to concurrent client");
            }
            System.out.println("PASS: three TCP clients connected and received concurrent responses.");
        } finally {
            send.countDown();
            clients.shutdownNow();
        }
    }

    private static Reponse requestAfterAllClientsConnect(String host, int port, CountDownLatch connected,
                                                          CountDownLatch send) throws Exception {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 5_000);
            socket.setSoTimeout(10_000);
            try (ObjectOutputStream output = new ObjectOutputStream(
                    new BufferedOutputStream(socket.getOutputStream()))) {
                output.flush();
                try (ObjectInputStream input = new ObjectInputStream(
                        new BufferedInputStream(socket.getInputStream()))) {
                    input.setObjectInputFilter(LocalAcceptanceChecks::responseFilter);
                    connected.countDown();
                    if (!send.await(10, TimeUnit.SECONDS)) throw new IOException("Client start barrier timed out.");
                    output.writeObject(new Request("acceptance-unknown-operation"));
                    output.flush();
                    Object response = input.readObject();
                    if (!(response instanceof Reponse result)) throw new IOException("Unexpected response type.");
                    return result;
                }
            }
        }
    }

    private static ObjectInputFilter.Status responseFilter(ObjectInputFilter.FilterInfo info) {
        Class<?> type = info.serialClass();
        if (type == null) return ObjectInputFilter.Status.UNDECIDED;
        while (type.isArray()) type = type.getComponentType();
        return type == Reponse.class || type == String.class
                ? ObjectInputFilter.Status.ALLOWED : ObjectInputFilter.Status.REJECTED;
    }

    private static void checkConnectionLoss() throws Exception {
        try {
            new ReservationClient().call(new Request("listRooms"));
            throw new AssertionError("Expected the unavailable service to fail.");
        } catch (IOException expected) {
            System.out.println("PASS: unavailable server surfaced as IOException: " + expected.getMessage());
        }
    }

    private static String environment(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static void require(boolean condition, String check) {
        if (!condition) throw new AssertionError("Failed: " + check);
    }
}

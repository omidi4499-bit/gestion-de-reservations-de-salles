package local.roomreserve.server;

import local.roomreserve.common.*;
import local.roomreserve.db.ReservationDAO;
import local.roomreserve.db.RoomDAO;
import local.roomreserve.db.UserDAO;
import local.roomreserve.logging.AuditLogger;

import java.io.*;
import java.net.*;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Loopback-first, bounded-thread TCP service for the desktop application. */
public final class ReservationServer {
    private static final int MAX_CLIENTS = 24;
    private final UserDAO users = new UserDAO();
    private final RoomDAO rooms = new RoomDAO();
    private final ReservationDAO reservations = new ReservationDAO();
    private final ConcurrentMap<String, Integer> sessions = new ConcurrentHashMap<>();
    private final ExecutorService workers = new ThreadPoolExecutor(
            MAX_CLIENTS, MAX_CLIENTS, 0L, TimeUnit.MILLISECONDS, new SynchronousQueue<>(),
            new ThreadFactory() {
        private final AtomicInteger count = new AtomicInteger();
        public Thread newThread(Runnable task) {
            Thread t = new Thread(task, "reservation-client-" + count.incrementAndGet());
            t.setDaemon(true);
            return t;
        }
    }, new ThreadPoolExecutor.AbortPolicy());

    public static void main(String[] args) throws IOException {
        String host = env("SERVER_HOST", "127.0.0.1");
        int port;
        try { port = Integer.parseInt(env("SERVER_PORT", "5000")); }
        catch (NumberFormatException ex) { throw new IllegalArgumentException("SERVER_PORT must be a number."); }
        InetAddress address = InetAddress.getByName(host);
        try (ServerSocket server = new ServerSocket()) {
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(address, port), MAX_CLIENTS);
            System.out.println("Reservation service listening on " + address.getHostAddress() + ":" + port);
            audit("system", "server-start", "SUCCESS listening on " + address.getHostAddress() + ":" + port);
            ReservationServer app = new ReservationServer();
            while (!server.isClosed()) {
                Socket socket = server.accept();
                socket.setSoTimeout(30_000);
                try {
                    app.workers.execute(new ClientHandler(app, socket));
                } catch (RejectedExecutionException full) {
                    try {
                        socket.close();
                    } catch (IOException closeError) {
                        System.err.println("Could not close rejected client socket: " +
                                closeError.getClass().getSimpleName());
                    }
                    System.err.println("Connection rejected: service is at capacity.");
                }
            }
        }
    }

    void handle(Socket socket) {
        try (Socket client = socket;
             ObjectOutputStream output = new ObjectOutputStream(new BufferedOutputStream(client.getOutputStream()))) {
            output.flush();
            try (ObjectInputStream input = new ObjectInputStream(new BufferedInputStream(client.getInputStream()))) {
                input.setObjectInputFilter(ReservationServer::filterInput);
                while (true) {
                    Object incoming;
                    try { incoming = input.readObject(); }
                    catch (EOFException | SocketException end) { break; }
                    Reponse response;
                    if (!(incoming instanceof Request request) || request.protocolVersion != 1) {
                        response = Reponse.error("Unsupported or malformed request.");
                    } else {
                        response = dispatch(request);
                    }
                    output.writeObject(response);
                    output.flush();
                    output.reset();
                }
            }
        } catch (Exception ex) {
            System.err.println("Client connection ended: " + ex.getClass().getSimpleName());
        }
    }

    private static ObjectInputFilter.Status filterInput(ObjectInputFilter.FilterInfo info) {
        if (info.depth() > 8 || info.references() > 100 || info.streamBytes() > 262_144)
            return ObjectInputFilter.Status.REJECTED;
        Class<?> type = info.serialClass();
        if (type == null) return ObjectInputFilter.Status.UNDECIDED;
        while (type.isArray()) type = type.getComponentType();
        if (type.isPrimitive() || type == String.class ||
                type == Request.class || type == RoomDto.class || type == ReservationDto.class)
            return ObjectInputFilter.Status.ALLOWED;
        return ObjectInputFilter.Status.REJECTED;
    }

    private Reponse dispatch(Request request) {
        Reponse response = dispatchRequest(request);
        Integer userId = request.sessionToken == null ? null : sessions.get(request.sessionToken);
        String actor = userId != null ? "user#" + userId : request.username;
        audit(actor, request.operation, (response.success ? "SUCCESS: " : "FAILURE: ") + response.message);
        return response;
    }

    private Reponse dispatchRequest(Request request) {
        try {
            String operation = request.operation == null ? "" : request.operation;
            switch (operation) {
                case "register": {
                    char[] password = chars(request.password);
                    try { return createSession(users.register(request.username, password)); }
                    finally { java.util.Arrays.fill(password, '\0'); request.password = null; }
                }
                case "login": {
                    char[] password = chars(request.password);
                    try {
                        UserDto user = users.authenticate(request.username == null ? "" : request.username.trim(), password);
                        return user == null ? Reponse.error("Email or password is incorrect.") : createSession(user);
                    } finally { java.util.Arrays.fill(password, '\0'); request.password = null; }
                }
                case "listRooms": {
                    requireSession(request);
                    Reponse r = Reponse.ok("Rooms loaded.");
                    r.rooms = rooms.findAll().toArray(new RoomDto[0]);
                    return r;
                }
                case "saveRoom": {
                    requireAdmin(request);
                    RoomDto room = requireRoom(request.room);
                    Reponse r = Reponse.ok("Room saved.");
                    r.createdId = rooms.save(room);
                    return r;
                }
                case "deleteRoom":
                    requireAdmin(request);
                    rooms.delete(request.id);
                    return Reponse.ok("Room deleted.");
                case "listReservations": {
                    UserDto user = requireSession(request);
                    List<ReservationDto> result = isAdmin(user) ? reservations.findAll() : reservations.findForUser(user.id);
                    Reponse r = Reponse.ok("Reservations loaded.");
                    r.reservations = result.toArray(new ReservationDto[0]);
                    return r;
                }
                case "createReservation": {
                    UserDto user = requireSession(request);
                    ReservationDto reservation = requireReservation(request.reservation);
                    reservation.userId = user.id;
                    reservation.status = "en_attente";
                    Reponse r = Reponse.ok("Reservation created.");
                    r.createdId = reservations.create(reservation);
                    return r;
                }
                case "updateReservation": {
                    UserDto user = requireSession(request);
                    boolean admin = isAdmin(user);
                    ReservationDto requested = requireReservation(request.reservation);
                    ReservationDto old = reservations.findById(requested.id);
                    if (old == null) return Reponse.error("Reservation not found.");
                    if (!admin && (old.userId != user.id || !"en_attente".equals(old.status)))
                        return Reponse.error("Only your pending reservations can be edited.");
                    requested.userId = old.userId;
                    if (!admin) requested.status = old.status;
                    else if (!validStatus(requested.status)) return Reponse.error("Reservation status is invalid.");
                    reservations.update(requested);
                    return Reponse.ok("Reservation updated.");
                }
                case "cancelReservation": {
                    UserDto user = requireSession(request);
                    ReservationDto old = reservations.findById(request.id);
                    if (old == null || (!isAdmin(user) && old.userId != user.id))
                        return Reponse.error("Reservation not found or access denied.");
                    reservations.cancel(request.id);
                    return Reponse.ok("Reservation cancelled.");
                }
                case "deleteReservation":
                    requireAdmin(request);
                    reservations.delete(request.id);
                    return Reponse.ok("Reservation deleted.");
                default:
                    return Reponse.error("Unknown operation.");
            }
        } catch (IllegalArgumentException ex) {
            return Reponse.error("Request contains invalid data.");
        } catch (SQLException ex) {
            String message = ex.getMessage() == null ? "" : ex.getMessage();
            if (message.startsWith("Choose ") || message.startsWith("Enter ") ||
                    message.startsWith("Reservation ") || message.startsWith("This room") ||
                    message.startsWith("Room ") || message.startsWith("That account") ||
                    message.startsWith("La salle est déjà réservée") ||
                    message.startsWith("Only your") || message.startsWith("Use a valid")) {
                return Reponse.error(message);
            }
            return Reponse.error("The request could not be completed. Check the input and local database setup.");
        } catch (SecurityException ex) {
            return Reponse.error(ex.getMessage());
        } catch (Exception ex) {
            return Reponse.error("The request could not be completed.");
        }
    }

    private Reponse createSession(UserDto user) {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.put(token, user.id);
        Reponse response = Reponse.ok("Signed in.");
        response.user = user;
        response.sessionToken = token;
        return response;
    }

    private UserDto requireSession(Request request) throws SQLException {
        Integer id = request.sessionToken == null ? null : sessions.get(request.sessionToken);
        if (id == null) throw new SecurityException("Please sign in again.");
        UserDto user = users.findById(id);
        if (user == null) {
            sessions.remove(request.sessionToken);
            throw new SecurityException("Please sign in again.");
        }
        return user;
    }

    private boolean isAdmin(UserDto user) { return "admin".equalsIgnoreCase(user.role); }
    private void requireAdmin(Request request) throws SQLException {
        if (!isAdmin(requireSession(request))) throw new SecurityException("Administrator access is required.");
    }

    private static RoomDto requireRoom(RoomDto room) {
        if (room == null) throw new IllegalArgumentException("Missing room.");
        return room;
    }
    private static ReservationDto requireReservation(ReservationDto reservation) {
        if (reservation == null) throw new IllegalArgumentException("Missing reservation.");
        return reservation;
    }
    private static boolean validStatus(String status) {
        return "en_attente".equals(status) || "approuvée".equals(status) ||
                "annulée".equals(status) || "terminée".equals(status) || "refusée".equals(status);
    }
    private static char[] chars(String value) { return value == null ? new char[0] : value.toCharArray(); }
    private static String env(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static void audit(String user, String operation, String result) {
        try {
            AuditLogger.record(user, operation, result);
        } catch (IOException ex) {
            System.err.println("Could not write audit log: " + ex.getClass().getSimpleName());
        }
    }
}

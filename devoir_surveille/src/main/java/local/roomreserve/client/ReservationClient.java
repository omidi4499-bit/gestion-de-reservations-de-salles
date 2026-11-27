package local.roomreserve.client;

import local.roomreserve.common.*;
import local.roomreserve.logging.AuditLogger;

import java.io.*;
import java.net.*;
import java.util.concurrent.TimeUnit;

/** Small versioned request/response client; configured for loopback by default. */
public final class ReservationClient {
    private final String host;
    private final int port;
    private volatile String sessionToken;
    private volatile String currentUserName;

    public ReservationClient() {
        host = env("SERVER_HOST", "127.0.0.1");
        try { port = Integer.parseInt(env("SERVER_PORT", "5000")); }
        catch (NumberFormatException ex) { throw new IllegalArgumentException("SERVER_PORT must be a number."); }
    }

    public Reponse call(Request request) throws IOException {
        if (!"login".equals(request.operation) && !"register".equals(request.operation))
            request.sessionToken = sessionToken;
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), (int) TimeUnit.SECONDS.toMillis(5));
            socket.setSoTimeout((int) TimeUnit.SECONDS.toMillis(15));
            try (ObjectOutputStream out = new ObjectOutputStream(new BufferedOutputStream(socket.getOutputStream()))) {
                out.flush();
                try (ObjectInputStream in = new ObjectInputStream(new BufferedInputStream(socket.getInputStream()))) {
                    in.setObjectInputFilter(ReservationClient::filterInput);
                    out.writeObject(request);
                    out.flush();
                    Object raw = in.readObject();
                    if (!(raw instanceof Reponse response) || response.protocolVersion != 1)
                        throw new IOException("The reservation service returned an unsupported response.");
                    if (response.success && response.sessionToken != null) {
                        sessionToken = response.sessionToken;
                        if (response.user != null) currentUserName = response.user.name;
                    }
                    return response;
                } catch (ClassNotFoundException ex) {
                    throw new IOException("The service protocol could not be read.", ex);
                }
            }
        } catch (IOException ex) {
            audit(request.operation, "FAILURE: server connection/request failed",
                    currentUserName == null ? request.username : currentUserName);
            throw ex;
        }
    }

    public void signOut() { sessionToken = null; currentUserName = null; }

    private static ObjectInputFilter.Status filterInput(ObjectInputFilter.FilterInfo info) {
        if (info.depth() > 8 || info.references() > 1000 || info.streamBytes() > 1_048_576)
            return ObjectInputFilter.Status.REJECTED;
        Class<?> type = info.serialClass();
        if (type == null) return ObjectInputFilter.Status.UNDECIDED;
        while (type.isArray()) type = type.getComponentType();
        if (type.isPrimitive() || type == String.class || type == Reponse.class ||
                type == UserDto.class || type == RoomDto.class || type == ReservationDto.class)
            return ObjectInputFilter.Status.ALLOWED;
        return ObjectInputFilter.Status.REJECTED;
    }

    private static String env(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static void audit(String operation, String result, String user) {
        try {
            AuditLogger.record(user, operation, result);
        } catch (IOException ex) {
            System.err.println("Could not write audit log: " + ex.getClass().getSimpleName());
        }
    }
}

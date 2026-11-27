package local.roomreserve.server;

import java.net.Socket;

public final class ClientHandler implements Runnable {
    private final ReservationServer server;
    private final Socket socket;

    public ClientHandler(ReservationServer server, Socket socket) {
        this.server = server;
        this.socket = socket;
    }

    @Override
    public void run() {
        server.handle(socket);
    }
}

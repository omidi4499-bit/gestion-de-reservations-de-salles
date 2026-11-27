import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;

public class ReservationClient {
    private static ReservationClient instance;
    private Socket socket;
    private ObjectOutputStream out;
    private ObjectInputStream in;
    private Utilisateur currentUser;

    public ReservationClient() throws Exception {
        this.socket = new Socket("localhost", ReservationServer.PORT);
        this.out = new ObjectOutputStream(socket.getOutputStream());
        this.in = new ObjectInputStream(socket.getInputStream());
    }

    public static synchronized ReservationClient getInstance() throws Exception {
        if (instance == null) {
            instance = new ReservationClient();
        }
        return instance;
    }

    public synchronized Response send(Request req) throws Exception {
        try {
            out.writeObject(req);
            out.flush();
            out.reset();
            return (Response) in.readObject();
        } catch (Exception e) {
            close();
            instance = null;
            throw new Exception("Perte de connexion avec le serveur : " + e.getMessage());
        }
    }

    public void close() {
        try {
            if (out != null) {
                out.writeObject(new Request("EXIT"));
                out.flush();
            }
        } catch (Exception ignored) {}
        try { if (socket != null) socket.close(); } catch (Exception ignored) {}
    }

    public Utilisateur getCurrentUser() { return currentUser; }
    public void setCurrentUser(Utilisateur currentUser) { this.currentUser = currentUser; }
}
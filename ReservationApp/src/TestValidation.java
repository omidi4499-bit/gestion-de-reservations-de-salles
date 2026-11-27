import java.io.File;
import java.sql.Date;
import java.sql.Time;
import java.util.List;
import java.util.concurrent.CountDownLatch;

public class TestValidation {
    public static void main(String[] args) throws Exception {
        System.out.println("=== 1. TEST AUTHENTIFICATION & CRUD ===");
        ReservationClient c1 = new ReservationClient();
        Request login = new Request("LOGIN");
        login.put("email", "youssef@ecole.ma");
        login.put("motDePasse", "pass1234");
        Response rLogin = c1.send(login);
        System.out.println("Auth : " + rLogin.isSuccess() + " -> " + rLogin.getMessage());
        Utilisateur u = (Utilisateur) rLogin.getData();

        Reservation res = new Reservation(u.getId(), 1, Date.valueOf("2026-12-18"),
                Time.valueOf("09:00:00"), Time.valueOf("11:00:00"), "Test CRUD", "confirmee");
        Request add = new Request("ADD_RES");
        add.put("reservation", res);
        System.out.println("Ajout : " + c1.send(add).getMessage());
        c1.close();

        System.out.println("\n=== 2 & 3. TEST 3 CLIENTS SIMULTANÉS & RÉSERVATIONS CONCURRENTES ===");
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch end = new CountDownLatch(3);
        String[][] comptes = {
            {"youssef@ecole.ma", "pass1234"},
            {"salma@ecole.ma", "salma2026"},
            {"karim@ecole.ma", "karim789"}
        };

        for (int i = 0; i < 3; i++) {
            final int idx = i;
            new Thread(() -> {
                try {
                    ReservationClient client = new ReservationClient();
                    Request reqL = new Request("LOGIN");
                    reqL.put("email", comptes[idx][0]);
                    reqL.put("motDePasse", comptes[idx][1]);
                    Utilisateur user = (Utilisateur) client.send(reqL).getData();

                    start.await(); // Départ simultané pour réserver Salle 2 de 14h à 16h
                    Reservation rConflit = new Reservation(user.getId(), 2, Date.valueOf("2026-12-22"),
                            Time.valueOf("14:00:00"), Time.valueOf("16:00:00"), "Concurrence " + idx, "confirmee");
                    Request reqAdd = new Request("ADD_RES");
                    reqAdd.put("reservation", rConflit);
                    Response rep = client.send(reqAdd);
                    System.out.println("Client " + (idx + 1) + " (" + comptes[idx][0] + ") -> " + rep.getMessage());
                    client.close();
                } catch (Exception e) {
                    e.printStackTrace();
                } finally {
                    end.countDown();
                }
            }).start();
        }
        Thread.sleep(400);
        start.countDown();
        end.await();

        System.out.println("\n=== 4. TEST FICHIERS (LOGS, CSV, BINAIRE) ===");
        ReservationDAO dao = new ReservationDAO();
        List<Reservation> all = dao.getAllReservations();
        FileManager.exportCSV(all, "reservations_export.csv");
        FileManager.saveBinary(all, "reservations.dat");
        List<Reservation> loaded = FileManager.loadBinary("reservations.dat");
        System.out.println("logs.txt existe : " + new File("logs.txt").exists());
        System.out.println("reservations_export.csv existe : " + new File("reservations_export.csv").exists());
        System.out.println("reservations.dat relu : " + loaded.size() + " réservation(s).");

        System.out.println("\n=== 5. TEST PERTE DE CONNEXION SERVEUR ===");
        try {
            ReservationClient cTest = new ReservationClient();
            cTest.close(); // Simule fermeture / perte de socket
            cTest.send(new Request("GET_SALLES"));
        } catch (Exception e) {
            System.out.println("Gestion propre de la déconnexion : " + e.getMessage());
        }
    }
}
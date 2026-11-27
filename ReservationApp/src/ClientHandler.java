import java.io.EOFException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class ClientHandler implements Runnable {
    private final Socket socket;
    private final ReservationDAO reservationDAO = new ReservationDAO();
    private String currentUserEmail = "Anonyme";

    private int currentUserId = -1;
    private String currentUserRole;

    public ClientHandler(Socket socket) {
        this.socket = socket;
    }

    @Override
    public void run() {
        try (ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream());
             ObjectInputStream in = new ObjectInputStream(socket.getInputStream())) {

            while (true) {
                Request req = (Request) in.readObject();
                if ("EXIT".equals(req.getAction())) break;

                Response res = handleRequest(req);
                out.writeObject(res);
                out.flush();
                out.reset();
            }
        } catch (EOFException ignored) {
        } catch (Exception e) {
            System.err.println("Client déconnecté (" + currentUserEmail + ") : " + e.getMessage());
        } finally {
            try { if (!socket.isClosed()) socket.close(); } catch (Exception ignored) {}
        }
    }

    private Response handleRequest(Request req) {
        if (req == null || req.getAction() == null) {
            return new Response(false, "Requête invalide.", null);
        }
        if (!"LOGIN".equals(req.getAction()) && currentUserId < 0) {
            return new Response(false, "Authentification requise.", null);
        }
        switch (req.getAction()) {
            case "LOGIN":
                return login((String) req.get("email"), (String) req.get("motDePasse"));

            case "GET_SALLES":
                return getAllSalles(false);

            case "GET_ALL_SALLES":
                return isAdmin() ? getAllSalles(true) : accessDenied();

            case "ADD_SALLE":
                return isAdmin() ? manageSalle("ADD", (Salle) req.get("salle")) : accessDenied();

            case "UPDATE_SALLE":
                return isAdmin() ? manageSalle("UPDATE", (Salle) req.get("salle")) : accessDenied();

            case "DELETE_SALLE":
                return isAdmin() ? deleteSalle((int) req.get("idSalle")) : accessDenied();

            case "ADD_RES":
                Reservation newReservation = (Reservation) req.get("reservation");
                if (newReservation == null) return new Response(false, "Réservation invalide.", null);
                newReservation.setIdUtilisateur(currentUserId);
                boolean added = reservationDAO.ajouterReservation(newReservation);
                FileManager.log(currentUserEmail, "AJOUT_RESERVATION (Salle #" + newReservation.getIdSalle() + ")",
                        added ? "CONFIRMÉE" : "INDISPONIBLE (Conflit)");
                return new Response(added,
                        added ? "Réservation enregistrée avec succès."
                              : "Indisponibilité : la salle est déjà réservée sur ce créneau ou fermée.", null);

            case "UPDATE_RES":
                Reservation updatedReservation = (Reservation) req.get("reservation");
                if (updatedReservation == null
                        || !isAdmin() && !ownsReservation(updatedReservation.getId())) return accessDenied();
                updatedReservation.setIdUtilisateur(currentUserId);
                boolean updated = reservationDAO.modifierReservation(updatedReservation);
                FileManager.log(currentUserEmail, "MODIFICATION_RESERVATION (#" + updatedReservation.getId() + ")",
                        updated ? "SUCCÈS" : "ÉCHEC (Conflit)");
                return new Response(updated,
                        updated ? "Réservation modifiée."
                                : "Indisponibilité : conflit détecté sur ce créneau.", null);

            case "CANCEL_RES":
                int idToCancel = (int) req.get("idReservation");
                if (!isAdmin() && !ownsReservation(idToCancel)) return accessDenied();
                boolean cancelled = reservationDAO.annulerReservation(idToCancel);
                FileManager.log(currentUserEmail, "ANNULATION_RESERVATION (#" + idToCancel + ")",
                        cancelled ? "ANNULÉE" : "ÉCHEC");
                return new Response(cancelled, cancelled ? "Réservation annulée." : "Erreur d'annulation.", null);

            case "DELETE_RES":
                int idToDelete = (int) req.get("idReservation");
                if (!isAdmin() && !ownsReservation(idToDelete)) return accessDenied();
                boolean deleted = reservationDAO.supprimerReservation(idToDelete);
                FileManager.log(currentUserEmail, "SUPPRESSION_RESERVATION (#" + idToDelete + ")",
                        deleted ? "SUPPRIMÉE" : "ÉCHEC");
                return new Response(deleted, deleted ? "Réservation supprimée." : "Erreur de suppression.", null);

            case "MY_RES":
                return new Response(true, "Vos réservations", reservationDAO.getReservationsByUser(currentUserId));

            case "ALL_RES":
                return isAdmin()
                        ? new Response(true, "Toutes les réservations", reservationDAO.getAllReservations())
                        : accessDenied();

            case "GET_STATS":
                return getStats(currentUserId);

            default:
                return new Response(false, "Action inconnue", null);
        }
    }

    private Response login(String email, String mdp) {
        String cleanEmail = (email == null) ? "" : email.trim();
        String cleanMdp = (mdp == null) ? "" : mdp;
        String sql = "SELECT * FROM Utilisateur WHERE email = ? AND motDePasse = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, cleanEmail);
            stmt.setString(2, cleanMdp);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    Utilisateur u = new Utilisateur(
                        rs.getInt("id"), rs.getString("nom"),
                        rs.getString("email"), "", rs.getString("role")
                    );
                    this.currentUserEmail = cleanEmail;
                    this.currentUserId = u.getId();
                    this.currentUserRole = u.getRole();
                    FileManager.log(cleanEmail, "AUTHENTIFICATION", "SUCCÈS");
                    return new Response(true, "Bienvenue " + u.getNom() + " !", u);
                }
            }
            FileManager.log(cleanEmail, "AUTHENTIFICATION", "ÉCHEC");
            return new Response(false, "Email ou mot de passe incorrect.", null);
        } catch (SQLException e) {
            System.err.println("Erreur SQL lors de l'authentification (" + cleanEmail + ") : " + e.getMessage());
            FileManager.log(cleanEmail, "AUTHENTIFICATION", "ERREUR_BD: " + e.getMessage());
            return new Response(false, "Erreur de connexion à la base de données : " + e.getMessage(), null);
        }
    }

    private boolean isAdmin() {
        return "admin".equalsIgnoreCase(currentUserRole);
    }

    private Response accessDenied() {
        return new Response(false, "Accès refusé.", null);
    }

    private boolean ownsReservation(int reservationId) {
        String sql = "SELECT 1 FROM Reservation WHERE id = ? AND idUtilisateur = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, reservationId);
            stmt.setInt(2, currentUserId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            System.err.println("Vérification du propriétaire de réservation impossible : " + e.getMessage());
            return false;
        }
    }

    private Response getAllSalles(boolean includeUnavailable) {
        List<Salle> salles = new ArrayList<>();
        String sql = includeUnavailable ? "SELECT * FROM Salle" : "SELECT * FROM Salle WHERE disponible = TRUE";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                salles.add(new Salle(
                    rs.getInt("id"), rs.getString("nom"), rs.getString("type"),
                    rs.getInt("capacite"), rs.getBoolean("disponible")
                ));
            }
            return new Response(true, "Salles chargées", salles);
        } catch (SQLException e) {
            return new Response(false, "Erreur SQL : " + e.getMessage(), null);
        }
    }

    private Response manageSalle(String mode, Salle s) {
        String sql = "ADD".equals(mode)
                ? "INSERT INTO Salle (nom, type, capacite, disponible) VALUES (?, ?, ?, ?)"
                : "UPDATE Salle SET nom = ?, type = ?, capacite = ?, disponible = ? WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, s.getNom());
            stmt.setString(2, s.getType());
            stmt.setInt(3, s.getCapacite());
            stmt.setBoolean(4, s.isDisponible());
            if ("UPDATE".equals(mode)) stmt.setInt(5, s.getId());
            boolean ok = stmt.executeUpdate() > 0;
            FileManager.log(currentUserEmail, mode + "_SALLE (" + s.getNom() + ")", ok ? "SUCCÈS" : "ÉCHEC");
            return new Response(ok, ok ? "Opération sur la salle réussie." : "Échec de l'opération.", null);
        } catch (SQLException e) {
            return new Response(false, "Erreur SQL : " + e.getMessage(), null);
        }
    }

    private Response deleteSalle(int idSalle) {
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement("DELETE FROM Salle WHERE id = ?")) {
            stmt.setInt(1, idSalle);
            boolean ok = stmt.executeUpdate() > 0;
            FileManager.log(currentUserEmail, "SUPPRESSION_SALLE (#" + idSalle + ")", ok ? "SUCCÈS" : "ÉCHEC");
            return new Response(ok, ok ? "Salle supprimée." : "Salle introuvable.", null);
        } catch (SQLException e) {
            return new Response(false, "Erreur SQL : " + e.getMessage(), null);
        }
    }

    private Response getStats(int idUser) {
        int[] stats = new int[4]; // [totalSalles, sallesDispo, totalResActives, mesRes]
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            try (ResultSet r1 = stmt.executeQuery("SELECT COUNT(*) FROM Salle")) {
                if (r1.next()) stats[0] = r1.getInt(1);
            }
            try (ResultSet r2 = stmt.executeQuery("SELECT COUNT(*) FROM Salle WHERE disponible = TRUE")) {
                if (r2.next()) stats[1] = r2.getInt(1);
            }
            try (ResultSet r3 = stmt.executeQuery("SELECT COUNT(*) FROM Reservation WHERE statut != 'annulee'")) {
                if (r3.next()) stats[2] = r3.getInt(1);
            }
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM Reservation WHERE idUtilisateur = ?")) {
                ps.setInt(1, idUser);
                try (ResultSet r4 = ps.executeQuery()) {
                    if (r4.next()) stats[3] = r4.getInt(1);
                }
            }
            return new Response(true, "OK", stats);
        } catch (SQLException e) {
            return new Response(false, "Erreur stats : " + e.getMessage(), stats);
        }
    }
}
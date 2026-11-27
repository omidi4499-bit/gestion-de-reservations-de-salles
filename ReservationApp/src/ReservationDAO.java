import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class ReservationDAO {

    // CREATE sécurisé au niveau BD (vérifie disponibilité + absence de chevauchement)
    public boolean ajouterReservation(Reservation res) {
        if (!validTimeRange(res)) return false;
        String lockSalleSql = "SELECT disponible FROM Salle WHERE id = ? FOR UPDATE";
        String checkConflitSql = "SELECT COUNT(*) FROM Reservation " +
                                 "WHERE idSalle = ? AND date = ? AND statut != 'annulee' " +
                                 "AND heureDebut < ? AND heureFin > ?";
        String insertSql = "INSERT INTO Reservation (idUtilisateur, idSalle, date, heureDebut, heureFin, motif, statut) " +
                           "VALUES (?, ?, ?, ?, ?, ?, ?)";

        Connection conn = null;
        try {
            conn = DatabaseConnection.getConnection();
            conn.setAutoCommit(false);

            // 1. Verrouiller la salle et vérifier si elle est disponible
            try (PreparedStatement lockStmt = conn.prepareStatement(lockSalleSql)) {
                lockStmt.setInt(1, res.getIdSalle());
                try (ResultSet rs = lockStmt.executeQuery()) {
                    if (!rs.next() || !rs.getBoolean("disponible")) {
                        conn.rollback();
                        return false;
                    }
                }
            }

            // 2. Vérifier le chevauchement horaire dans la BD
            try (PreparedStatement checkStmt = conn.prepareStatement(checkConflitSql)) {
                checkStmt.setInt(1, res.getIdSalle());
                checkStmt.setDate(2, res.getDate());
                checkStmt.setTime(3, res.getHeureFin());
                checkStmt.setTime(4, res.getHeureDebut());
                try (ResultSet rs = checkStmt.executeQuery()) {
                    if (rs.next() && rs.getInt(1) > 0) {
                        conn.rollback();
                        return false;
                    }
                }
            }

            // 3. Insérer la réservation
            try (PreparedStatement insertStmt = conn.prepareStatement(insertSql)) {
                insertStmt.setInt(1, res.getIdUtilisateur());
                insertStmt.setInt(2, res.getIdSalle());
                insertStmt.setDate(3, res.getDate());
                insertStmt.setTime(4, res.getHeureDebut());
                insertStmt.setTime(5, res.getHeureFin());
                insertStmt.setString(6, res.getMotif());
                insertStmt.setString(7, res.getStatut());
                insertStmt.executeUpdate();
            }

            conn.commit();
            return true;
        } catch (SQLException e) {
            if (conn != null) try { conn.rollback(); } catch (SQLException ignored) {}
            e.printStackTrace();
            return false;
        } finally {
            if (conn != null) try { conn.setAutoCommit(true); conn.close(); } catch (SQLException ignored) {}
        }
    }

    // READ (Toutes les réservations)
    public List<Reservation> getAllReservations() {
        List<Reservation> liste = new ArrayList<>();
        String sql = "SELECT * FROM Reservation ORDER BY date DESC, heureDebut ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                liste.add(mapReservation(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return liste;
    }

    // READ (Réservations d'un utilisateur)
    public List<Reservation> getReservationsByUser(int idUtilisateur) {
        List<Reservation> liste = new ArrayList<>();
        String sql = "SELECT * FROM Reservation WHERE idUtilisateur = ? ORDER BY date DESC, heureDebut ASC";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, idUtilisateur);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    liste.add(mapReservation(rs));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return liste;
    }

    // UPDATE sécurisé (vérifie aussi les conflits si non annulée)
    public boolean modifierReservation(Reservation res) {
        if (!"annulee".equalsIgnoreCase(res.getStatut()) && !validTimeRange(res)) return false;
        String lockSalleSql = "SELECT disponible FROM Salle WHERE id = ? FOR UPDATE";
        String checkConflitSql = "SELECT COUNT(*) FROM Reservation " +
                                 "WHERE idSalle = ? AND date = ? AND id != ? AND statut != 'annulee' " +
                                 "AND heureDebut < ? AND heureFin > ?";
        String updateSql = "UPDATE Reservation SET idSalle = ?, date = ?, heureDebut = ?, heureFin = ?, motif = ?, statut = ? WHERE id = ?";

        Connection conn = null;
        try {
            conn = DatabaseConnection.getConnection();
            conn.setAutoCommit(false);

            if (!"annulee".equalsIgnoreCase(res.getStatut())) {
                try (PreparedStatement lockStmt = conn.prepareStatement(lockSalleSql)) {
                    lockStmt.setInt(1, res.getIdSalle());
                    try (ResultSet rs = lockStmt.executeQuery()) {
                        if (!rs.next() || !rs.getBoolean("disponible")) {
                            conn.rollback();
                            return false;
                        }
                    }
                }

                try (PreparedStatement checkStmt = conn.prepareStatement(checkConflitSql)) {
                    checkStmt.setInt(1, res.getIdSalle());
                    checkStmt.setDate(2, res.getDate());
                    checkStmt.setInt(3, res.getId());
                    checkStmt.setTime(4, res.getHeureFin());
                    checkStmt.setTime(5, res.getHeureDebut());
                    try (ResultSet rs = checkStmt.executeQuery()) {
                        if (rs.next() && rs.getInt(1) > 0) {
                            conn.rollback();
                            return false;
                        }
                    }
                }
            }

            try (PreparedStatement stmt = conn.prepareStatement(updateSql)) {
                stmt.setInt(1, res.getIdSalle());
                stmt.setDate(2, res.getDate());
                stmt.setTime(3, res.getHeureDebut());
                stmt.setTime(4, res.getHeureFin());
                stmt.setString(5, res.getMotif());
                stmt.setString(6, res.getStatut());
                stmt.setInt(7, res.getId());
                if (stmt.executeUpdate() == 0) {
                    try (PreparedStatement exists = conn.prepareStatement(
                            "SELECT id FROM Reservation WHERE id = ?")) {
                        exists.setInt(1, res.getId());
                        try (ResultSet rs = exists.executeQuery()) {
                            if (!rs.next()) {
                                conn.rollback();
                                return false;
                            }
                        }
                    }
                }
            }

            conn.commit();
            return true;
        } catch (SQLException e) {
            if (conn != null) try { conn.rollback(); } catch (SQLException ignored) {}
            e.printStackTrace();
            return false;
        } finally {
            if (conn != null) try { conn.setAutoCommit(true); conn.close(); } catch (SQLException ignored) {}
        }
    }

    // ANNULATION (Passe statut à 'annulee')
    public boolean annulerReservation(int idReservation) {
        String sql = "UPDATE Reservation SET statut = 'annulee' WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, idReservation);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    // DELETE physique
    public boolean supprimerReservation(int idReservation) {
        String sql = "DELETE FROM Reservation WHERE id = ?";
        try (Connection conn = DatabaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, idReservation);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    private Reservation mapReservation(ResultSet rs) throws SQLException {
        return new Reservation(
            rs.getInt("id"),
            rs.getInt("idUtilisateur"),
            rs.getInt("idSalle"),
            rs.getDate("date"),
            rs.getTime("heureDebut"),
            rs.getTime("heureFin"),
            rs.getString("motif"),
            rs.getString("statut")
        );
    }

    private boolean validTimeRange(Reservation reservation) {
        return reservation != null
                && reservation.getDate() != null
                && reservation.getHeureDebut() != null
                && reservation.getHeureFin() != null
                && reservation.getHeureDebut().before(reservation.getHeureFin());
    }
}
package local.roomreserve.db;

import local.roomreserve.common.ReservationDto;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** JDBC reservation repository. All values are bound parameters; connections are caller-independent. */
public final class ReservationDAO {
    private static final String SELECT_COLUMNS =
            "r.id, r.idUtilisateur, r.idSalle, r.`date`, r.heureDebut, r.heureFin, r.motif, r.statut, " +
            "u.nom, s.type";

    public int create(ReservationDto r) throws SQLException {
        validate(r);
        String sql = "INSERT INTO Reservation (idUtilisateur,idSalle,`date`,heureDebut,heureFin,motif,statut) " +
                "VALUES (?,?,?,?,?,?,?)";
        try (Connection c = DatabaseConnection.getConnection()) {
            c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            c.setAutoCommit(false);
            try {
                lockAndCheckAvailability(c, r, 0);
                int id;
                try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                    bind(ps, r);
                    ps.setString(7, "en_attente");
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) throw new SQLException("Reservation insert returned no identifier.");
                        id = keys.getInt(1);
                    }
                }
                c.commit();
                return id;
            } catch (SQLException | RuntimeException ex) {
                rollback(c, ex);
                throw ex;
            }
        }
    }

    public ReservationDto findById(int id) throws SQLException {
        String sql = "SELECT " + SELECT_COLUMNS + " FROM Reservation r " +
                "JOIN Utilisateur u ON u.id=r.idUtilisateur JOIN Salle s ON s.id=r.idSalle WHERE r.id=?";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? map(rs) : null; }
        }
    }

    public List<ReservationDto> findAll() throws SQLException {
        return findForUser(0);
    }

    public List<ReservationDto> findForUser(int userId) throws SQLException {
        String sql = "SELECT " + SELECT_COLUMNS + " FROM Reservation r " +
                "JOIN Utilisateur u ON u.id=r.idUtilisateur JOIN Salle s ON s.id=r.idSalle " +
                (userId > 0 ? "WHERE r.idUtilisateur=? " : "") + "ORDER BY r.`date` DESC,r.heureDebut";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            if (userId > 0) ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                List<ReservationDto> result = new ArrayList<>();
                while (rs.next()) result.add(map(rs));
                return result;
            }
        }
    }

    public void update(ReservationDto r) throws SQLException {
        validate(r);
        String sql = "UPDATE Reservation SET idSalle=?,`date`=?,heureDebut=?,heureFin=?,motif=?,statut=? WHERE id=?";
        try (Connection c = DatabaseConnection.getConnection()) {
            c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            c.setAutoCommit(false);
            try {
                lockAndCheckAvailability(c, r, r.id);
                try (PreparedStatement ps = c.prepareStatement(sql)) {
                    ps.setInt(1, r.roomId);
                    ps.setDate(2, Date.valueOf(r.date));
                    ps.setTime(3, Time.valueOf(r.startTime));
                    ps.setTime(4, Time.valueOf(r.endTime));
                    ps.setString(5, r.reason);
                    ps.setString(6, r.status);
                    ps.setInt(7, r.id);
                    if (ps.executeUpdate() != 1) throw new SQLException("Reservation not found.");
                }
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                rollback(c, ex);
                throw ex;
            }
        }
    }

    public void cancel(int id) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE Reservation SET statut='annulée' WHERE id=? AND statut IN ('en_attente','approuvée')")) {
            ps.setInt(1, id);
            if (ps.executeUpdate() != 1) throw new SQLException("Reservation cannot be cancelled in its current state.");
        }
    }

    public void delete(int id) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM Reservation WHERE id=?")) {
            ps.setInt(1, id);
            if (ps.executeUpdate() != 1) throw new SQLException("Reservation not found.");
        }
    }

    private static void lockAndCheckAvailability(Connection c, ReservationDto r, int excludedId) throws SQLException {
        // The database row lock serializes reservation checks for this room across transactions.
        try (PreparedStatement room = c.prepareStatement("SELECT disponible FROM Salle WHERE id=? FOR UPDATE")) {
            room.setInt(1, r.roomId);
            try (ResultSet rs = room.executeQuery()) {
                if (!rs.next() || !rs.getBoolean(1)) throw new SQLException("Room is missing or unavailable.");
            }
        }
        String sql = "SELECT COUNT(*) FROM Reservation WHERE idSalle=? AND `date`=? " +
                "AND statut IN ('en_attente','approuvée') AND id<>? AND heureDebut < ? AND heureFin > ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, r.roomId);
            ps.setDate(2, Date.valueOf(r.date));
            ps.setInt(3, excludedId);
            ps.setTime(4, Time.valueOf(r.endTime));
            ps.setTime(5, Time.valueOf(r.startTime));
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                if (rs.getInt(1) > 0) {
                    throw new SQLException("La salle est déjà réservée sur un créneau qui chevauche cet horaire.");
                }
            }
        }
    }

    private static void bind(PreparedStatement ps, ReservationDto r) throws SQLException {
        ps.setInt(1, r.userId);
        ps.setInt(2, r.roomId);
        ps.setDate(3, Date.valueOf(r.date));
        ps.setTime(4, Time.valueOf(r.startTime));
        ps.setTime(5, Time.valueOf(r.endTime));
        ps.setString(6, r.reason);
    }

    private static void validate(ReservationDto r) throws SQLException {
        try {
            if (r == null || r.userId < 1 || r.roomId < 1 ||
                    !Time.valueOf(r.startTime).before(Time.valueOf(r.endTime)) ||
                    Date.valueOf(r.date).before(new Date(System.currentTimeMillis() - 86_400_000L))) {
                throw new SQLException("Reservation details are invalid.");
            }
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new SQLException("Use a valid date (yyyy-mm-dd) and times (HH:mm:ss).");
        }
    }

    private static ReservationDto map(ResultSet rs) throws SQLException {
        ReservationDto r = new ReservationDto();
        r.id = rs.getInt(1); r.userId = rs.getInt(2); r.roomId = rs.getInt(3);
        r.date = rs.getDate(4).toString(); r.startTime = rs.getTime(5).toString();
        r.endTime = rs.getTime(6).toString(); r.reason = rs.getString(7); r.status = rs.getString(8);
        r.userName = rs.getString(9); r.roomName = rs.getString(10);
        return r;
    }

    private static void rollback(Connection c, Exception original) {
        try { c.rollback(); } catch (SQLException rollbackError) { original.addSuppressed(rollbackError); }
    }
}

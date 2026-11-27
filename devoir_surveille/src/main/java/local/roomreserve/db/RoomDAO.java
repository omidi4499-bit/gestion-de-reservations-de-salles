package local.roomreserve.db;

import local.roomreserve.common.RoomDto;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public final class RoomDAO {
    public List<RoomDto> findAll() throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT id,`type`,capacite,disponible FROM Salle ORDER BY id");
             ResultSet rs = ps.executeQuery()) {
            List<RoomDto> rooms = new ArrayList<>();
            while (rs.next()) rooms.add(new RoomDto(rs.getInt(1), rs.getString(2), rs.getInt(3), rs.getBoolean(4)));
            return rooms;
        }
    }

    public int save(RoomDto room) throws SQLException {
        if (room == null || room.type == null || room.type.isBlank() || room.type.trim().length() > 100
                || room.capacity < 1 || room.capacity > 10000) {
            throw new SQLException("Enter a room type (max 100 characters) and capacity above zero.");
        }
        String sql = room.id > 0
                ? "UPDATE Salle SET `type`=?,capacite=?,disponible=? WHERE id=?"
                : "INSERT INTO Salle (`type`,capacite,disponible) VALUES (?,?,?)";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, room.type.trim());
            ps.setInt(2, room.capacity);
            ps.setBoolean(3, room.available);
            if (room.id > 0) ps.setInt(4, room.id);
            if (ps.executeUpdate() != 1) throw new SQLException("Room not found.");
            if (room.id > 0) return room.id;
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Room insert returned no identifier.");
                return keys.getInt(1);
            }
        }
    }

    public void delete(int id) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement check = c.prepareStatement("SELECT COUNT(*) FROM Reservation WHERE idSalle=?")) {
            check.setInt(1, id);
            try (ResultSet rs = check.executeQuery()) {
                rs.next();
                if (rs.getInt(1) > 0) throw new SQLException("Room has reservation history; mark it unavailable instead.");
            }
        }
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM Salle WHERE id=?")) {
            ps.setInt(1, id);
            if (ps.executeUpdate() != 1) throw new SQLException("Room not found.");
        }
    }
}

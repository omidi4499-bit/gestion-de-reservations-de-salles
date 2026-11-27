package local.roomreserve.db;

import local.roomreserve.common.UserDto;
import local.roomreserve.security.PasswordHasher;

import java.sql.*;

public final class UserDAO {
    public UserDto findById(int id) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT id,nom,role FROM Utilisateur WHERE id=?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new UserDto(rs.getInt(1), rs.getString(2), rs.getString(3)) : null;
            }
        }
    }

    public UserDto authenticate(String name, char[] password) throws SQLException {
        String sql = "SELECT id,nom,motDePasse,role FROM Utilisateur WHERE nom=?";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                String hash = rs.getString("motDePasse");
                if (!PasswordHasher.verify(password, hash)) return null;
                return new UserDto(rs.getInt("id"), rs.getString("nom"), rs.getString("role"));
            }
        }
    }

    public UserDto register(String name, char[] password) throws SQLException {
        String normalized = name == null ? "" : name.trim();
        if (!normalized.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+") || normalized.length() > 100 ||
                password == null || password.length < 10 || password.length > 256) {
            throw new SQLException("Enter a valid email address and a password of at least 10 characters.");
        }
        String sql = "INSERT INTO Utilisateur (nom,motDePasse,role) VALUES (?,?, 'utilisateur')";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, normalized);
            ps.setString(2, PasswordHasher.hash(password));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Account registration failed.");
                return new UserDto(keys.getInt(1), normalized, "utilisateur");
            }
        } catch (SQLIntegrityConstraintViolationException ex) {
            throw new SQLException("That account name is already in use.");
        }
    }
}

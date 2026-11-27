package local.roomreserve.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/** Central JDBC connection provider for the local reservationDB database. */
public final class DatabaseConnection {
    public static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/reservationDB?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";

    private DatabaseConnection() {}

    public static Connection getConnection() throws SQLException {
        String url = value("DB_URL", DEFAULT_URL);
        String user = value("DB_USER", "");
        String password = value("DB_PASSWORD", "");
        if (user.isBlank() || password.isBlank()) {
            throw new SQLException("Set DB_USER and DB_PASSWORD in the service environment.");
        }
        return DriverManager.getConnection(url, user, password);
    }

    private static String value(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }
}

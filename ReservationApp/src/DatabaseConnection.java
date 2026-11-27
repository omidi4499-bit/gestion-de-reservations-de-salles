import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public class DatabaseConnection {
    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/reservationdb?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
    private static final String DEFAULT_USER = "root";
    private static final String DEFAULT_PASSWORD = "";

    private static volatile String url = DEFAULT_URL;
    private static volatile String user = DEFAULT_USER;
    private static volatile String password = DEFAULT_PASSWORD;

    static {
        reloadConfig();
    }

    public static synchronized void reloadConfig() {
        String loadedUrl = DEFAULT_URL;
        String loadedUser = DEFAULT_USER;
        String loadedPassword = DEFAULT_PASSWORD;

        File configFile = findExistingConfigFile();
        if (configFile != null && configFile.isFile()) {
            Properties props = new Properties();
            try (InputStreamReader reader = new InputStreamReader(
                    new FileInputStream(configFile), StandardCharsets.UTF_8)) {
                props.load(reader);
                loadedUrl = props.getProperty("db.url", loadedUrl).trim();
                loadedUser = props.getProperty("db.user", loadedUser).trim();
                loadedPassword = props.getProperty("db.password", loadedPassword);
            } catch (IOException e) {
                System.err.println("Impossible de lire " + configFile.getAbsolutePath() + " : " + e.getMessage());
            }
        }

        String envUrl = System.getenv("RESERVATION_DB_URL");
        String envUser = System.getenv("RESERVATION_DB_USER");
        String envPassword = System.getenv("RESERVATION_DB_PASSWORD");

        url = (envUrl != null && !envUrl.isBlank()) ? envUrl.trim() : loadedUrl;
        user = (envUser != null && !envUser.isBlank()) ? envUser.trim() : loadedUser;
        password = (envPassword != null) ? envPassword : loadedPassword;
    }

    public static synchronized void saveConfig(String newUrl, String newUser, String newPassword) throws IOException {
        String cleanUrl = (newUrl == null || newUrl.isBlank()) ? DEFAULT_URL : newUrl.trim();
        String cleanUser = (newUser == null || newUser.isBlank()) ? DEFAULT_USER : newUser.trim();
        String cleanPassword = (newPassword == null) ? "" : newPassword;

        Properties props = new Properties();
        props.setProperty("db.url", cleanUrl);
        props.setProperty("db.user", cleanUser);
        props.setProperty("db.password", cleanPassword);

        File target = getWritableConfigFile();
        try (OutputStreamWriter writer = new OutputStreamWriter(
                new FileOutputStream(target), StandardCharsets.UTF_8)) {
            props.store(writer, "Configuration MySQL pour ReservationDB");
        }

        url = cleanUrl;
        user = cleanUser;
        password = cleanPassword;
    }

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    public static String testConnection() {
        try (Connection conn = getConnection()) {
            return conn.isValid(3) ? null : "Connexion MySQL invalide.";
        } catch (SQLException e) {
            return e.getMessage();
        }
    }

    public static String getUrl() { return url; }
    public static String getUser() { return user; }
    public static String getPassword() { return password; }

    public static File getConfigFilePath() {
        File existing = findExistingConfigFile();
        return existing != null ? existing : getWritableConfigFile();
    }

    private static File findExistingConfigFile() {
        File cwdFile = new File("db.properties");
        if (cwdFile.isFile()) return cwdFile;

        File codeDir = getCodeBaseDirectory();
        if (codeDir != null) {
            File jarSibling = new File(codeDir, "db.properties");
            if (jarSibling.isFile()) return jarSibling;
        }
        return null;
    }

    private static File getWritableConfigFile() {
        File codeDir = getCodeBaseDirectory();
        if (codeDir != null && codeDir.isDirectory() && codeDir.canWrite()) {
            return new File(codeDir, "db.properties");
        }
        return new File("db.properties");
    }

    private static File getCodeBaseDirectory() {
        try {
            File location = new File(DatabaseConnection.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI());
            return location.isFile() ? location.getParentFile() : location;
        } catch (Exception ignored) {
            return null;
        }
    }
}

import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.net.BindException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class ReservationServer {
    public static final int PORT = 5000;

    private static JFrame frame;
    private static JLabel lblServerStatus;
    private static JLabel lblDbStatus;
    private static JTextArea logArea;

    public static void main(String[] args) {
        boolean forceNoGui = false;
        for (String arg : args) {
            if ("--nogui".equalsIgnoreCase(arg) || "--console".equalsIgnoreCase(arg)) {
                forceNoGui = true;
                break;
            }
        }

        boolean useGui = !forceNoGui
                && System.console() == null
                && !GraphicsEnvironment.isHeadless();

        if (useGui) {
            initGui();
        }

        System.out.println("=== ReservationServer démarré sur le port " + PORT + " ===");
        System.out.println("Configuration MySQL : " + DatabaseConnection.getUrl()
                + " (utilisateur: " + DatabaseConnection.getUser() + ")");

        String dbError = DatabaseConnection.testConnection();
        if (dbError == null) {
            System.out.println("Base de données ReservationDB : CONNEXION OK");
            updateDbBadge(true, "Base de données : Connectée (ReservationDB)");
        } else {
            System.err.println("Base de données ReservationDB : ERREUR -> " + dbError);
            updateDbBadge(false, "Base de données : Erreur (" + dbError + ")");
            if (useGui) {
                SwingUtilities.invokeLater(() -> showDbConfigDialog(dbError));
            }
        }

        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            updateServerBadge(true, "Serveur TCP : En écoute sur le port " + PORT);
            int count = 0;
            while (true) {
                Socket clientSocket = serverSocket.accept();
                count++;
                Thread t = new Thread(new ClientHandler(clientSocket), "ClientThread-" + count);
                t.start();
                System.out.println("Client connecté -> " + t.getName()
                        + " (" + clientSocket.getRemoteSocketAddress() + ")");
            }
        } catch (BindException e) {
            String msg = "Le port " + PORT + " est déjà utilisé (le serveur tourne peut-être déjà).";
            System.err.println(msg);
            updateServerBadge(false, "Serveur TCP : Port " + PORT + " déjà occupé");
            if (useGui) {
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
                        frame, msg, "Port occupé", JOptionPane.ERROR_MESSAGE));
            }
        } catch (IOException e) {
            System.err.println("Erreur serveur : " + e);
            updateServerBadge(false, "Serveur TCP : Erreur (" + e.getMessage() + ")");
        }
    }

    private static void initGui() {
        try {
            SwingUtilities.invokeAndWait(() -> {
                try {
                    UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                } catch (ClassNotFoundException | InstantiationException | IllegalAccessException
                         | UnsupportedLookAndFeelException e) {
                    System.err.println("Impossible de charger le thème système : " + e);
                }

                frame = new JFrame("ReservationServer - Port " + PORT);
                frame.setSize(760, 460);
                frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
                frame.setLocationRelativeTo(null);

                JPanel topPanel = new JPanel(new GridLayout(2, 1, 6, 6));
                topPanel.setBorder(BorderFactory.createEmptyBorder(10, 12, 8, 12));

                lblServerStatus = new JLabel("Serveur TCP : Démarrage...");
                lblServerStatus.setFont(new Font("Segoe UI", Font.BOLD, 13));
                lblDbStatus = new JLabel("Base de données : Vérification...");
                lblDbStatus.setFont(new Font("Segoe UI", Font.BOLD, 13));

                topPanel.add(lblServerStatus);
                topPanel.add(lblDbStatus);

                logArea = new JTextArea();
                logArea.setEditable(false);
                logArea.setFont(new Font("Consolas", Font.PLAIN, 12));
                JScrollPane scroll = new JScrollPane(logArea);
                scroll.setBorder(BorderFactory.createTitledBorder("Journal du serveur"));

                JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
                JButton btnTestDb = new JButton("Tester la connexion MySQL");
                JButton btnConfigDb = new JButton("Configurer MySQL...");
                JButton btnClear = new JButton("Effacer le journal");

                btnTestDb.addActionListener(e -> testDbFromUi());
                btnConfigDb.addActionListener(e -> showDbConfigDialog(null));
                btnClear.addActionListener(e -> logArea.setText(""));

                buttons.add(btnTestDb);
                buttons.add(btnConfigDb);
                buttons.add(btnClear);

                frame.setLayout(new BorderLayout());
                frame.add(topPanel, BorderLayout.NORTH);
                frame.add(scroll, BorderLayout.CENTER);
                frame.add(buttons, BorderLayout.SOUTH);
                frame.setVisible(true);

                redirectStreams();
            });
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Initialisation de l'interface interrompue : " + e);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            System.err.println("Erreur lors de l'initialisation de l'interface : "
                    + (cause != null ? cause : e));
        }
    }

    private static void redirectStreams() {
        PrintStream origOut = System.out;
        PrintStream origErr = System.err;
        System.setOut(new PrintStream(new DualOutputStream(origOut, logArea), true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(new DualOutputStream(origErr, logArea), true, StandardCharsets.UTF_8));
    }

    private static void testDbFromUi() {
        DatabaseConnection.reloadConfig();
        String err = DatabaseConnection.testConnection();
        if (err == null) {
            updateDbBadge(true, "Base de données : Connectée (ReservationDB)");
            System.out.println("Test MySQL : CONNEXION OK");
            JOptionPane.showMessageDialog(frame, "Connexion à ReservationDB réussie !",
                    "MySQL OK", JOptionPane.INFORMATION_MESSAGE);
        } else {
            updateDbBadge(false, "Base de données : Erreur (" + err + ")");
            System.err.println("Test MySQL : ÉCHEC -> " + err);
            JOptionPane.showMessageDialog(frame, "Échec de connexion MySQL :\n" + err,
                    "Erreur MySQL", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void showDbConfigDialog(String initialError) {
        JTextField txtUrl = new JTextField(DatabaseConnection.getUrl(), 40);
        JTextField txtUser = new JTextField(DatabaseConnection.getUser(), 20);
        JPasswordField txtPass = new JPasswordField(DatabaseConnection.getPassword(), 20);

        JPanel panel = new JPanel(new BorderLayout(8, 8));
        if (initialError != null) {
            JLabel warn = new JLabel("<html><b>Connexion MySQL échouée :</b> "
                    + initialError + "<br>Saisissez vos identifiants MySQL ci-dessous :</html>");
            warn.setForeground(new Color(180, 30, 30));
            panel.add(warn, BorderLayout.NORTH);
        }

        JPanel form = new JPanel(new GridLayout(3, 2, 8, 8));
        form.add(new JLabel("URL JDBC :"));
        form.add(txtUrl);
        form.add(new JLabel("Utilisateur MySQL :"));
        form.add(txtUser);
        form.add(new JLabel("Mot de passe MySQL :"));
        form.add(txtPass);
        panel.add(form, BorderLayout.CENTER);

        int res = JOptionPane.showConfirmDialog(
                frame, panel, "Configuration MySQL (db.properties)",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        if (res == JOptionPane.OK_OPTION) {
            try {
                DatabaseConnection.saveConfig(
                        txtUrl.getText(), txtUser.getText(), new String(txtPass.getPassword()));
                System.out.println("Configuration enregistrée dans : "
                        + DatabaseConnection.getConfigFilePath().getAbsolutePath());
                testDbFromUi();
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(frame,
                        "Erreur lors de l'enregistrement de db.properties : " + ex.getMessage(),
                        "Erreur Fichier", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private static void updateServerBadge(boolean ok, String text) {
        if (lblServerStatus == null) return;
        SwingUtilities.invokeLater(() -> {
            lblServerStatus.setText(text);
            lblServerStatus.setForeground(ok ? new Color(25, 135, 84) : new Color(200, 35, 51));
        });
    }

    private static void updateDbBadge(boolean ok, String text) {
        if (lblDbStatus == null) return;
        SwingUtilities.invokeLater(() -> {
            lblDbStatus.setText(text);
            lblDbStatus.setForeground(ok ? new Color(25, 135, 84) : new Color(200, 35, 51));
        });
    }

    private static class DualOutputStream extends OutputStream {
        private final PrintStream console;
        private final JTextArea area;
        private final java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();

        DualOutputStream(PrintStream console, JTextArea area) {
            this.console = console;
            this.area = area;
        }

        @Override
        public synchronized void write(int b) {
            console.write(b);
            buffer.write(b);
            if (b == '\n') {
                flushBuffer();
            }
        }

        @Override
        public synchronized void write(byte[] b, int off, int len) {
            console.write(b, off, len);
            buffer.write(b, off, len);
            for (int i = off; i < off + len; i++) {
                if (b[i] == '\n') {
                    flushBuffer();
                    break;
                }
            }
        }

        @Override
        public synchronized void flush() {
            console.flush();
            flushBuffer();
        }

        private void flushBuffer() {
            if (buffer.size() == 0) return;
            String text = buffer.toString(StandardCharsets.UTF_8);
            buffer.reset();
            SwingUtilities.invokeLater(() -> {
                area.append(text);
                area.setCaretPosition(area.getDocument().getLength());
            });
        }
    }
}

import javax.swing.*;
import java.awt.*;

public class LoginFrame extends JFrame {
    private JTextField txtEmail;
    private JPasswordField txtPass;
    private JButton btnLogin;

    public LoginFrame() {
        setTitle("Authentification - ReservationDB");
        setSize(400, 250);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setResizable(false);

        JPanel panel = new JPanel(new BorderLayout(10, 15));
        panel.setBorder(BorderFactory.createEmptyBorder(20, 25, 20, 25));

        JLabel title = new JLabel("Connexion au Système", SwingConstants.CENTER);
        title.setFont(new Font("Segoe UI", Font.BOLD, 18));
        panel.add(title, BorderLayout.NORTH);

        JPanel fields = new JPanel(new GridLayout(2, 2, 10, 12));
        fields.add(new JLabel("Email :"));
        txtEmail = new JTextField("admin@ecole.ma");
        fields.add(txtEmail);

        fields.add(new JLabel("Mot de passe :"));
        txtPass = new JPasswordField("admin123");
        fields.add(txtPass);
        panel.add(fields, BorderLayout.CENTER);

        btnLogin = new JButton("Se connecter");
        btnLogin.setFont(new Font("Segoe UI", Font.BOLD, 14));
        btnLogin.addActionListener(e -> authentifier());
        panel.add(btnLogin, BorderLayout.SOUTH);

        getRootPane().setDefaultButton(btnLogin);
        add(panel);
    }

    private void authentifier() {
        String email = txtEmail.getText().trim();
        String mdp = new String(txtPass.getPassword());
        btnLogin.setEnabled(false);

        // Exécution asynchrone via SwingWorker pour ne pas bloquer l'UI
        new SwingWorker<Response, Void>() {
            @Override
            protected Response doInBackground() throws Exception {
                ReservationClient client = ReservationClient.getInstance();
                Request req = new Request("LOGIN");
                req.put("email", email);
                req.put("motDePasse", mdp);
                return client.send(req);
            }

            @Override
            protected void done() {
                btnLogin.setEnabled(true);
                try {
                    Response res = get();
                    if (res.isSuccess()) {
                        Utilisateur u = (Utilisateur) res.getData();
                        ReservationClient.getInstance().setCurrentUser(u);
                        dispose();
                        new MainFrame().setVisible(true);
                    } else {
                        JOptionPane.showMessageDialog(LoginFrame.this, res.getMessage(), "Échec", JOptionPane.ERROR_MESSAGE);
                    }
                } catch (Exception ex) {
                    Throwable cause = (ex.getCause() != null) ? ex.getCause() : ex;
                    JOptionPane.showMessageDialog(LoginFrame.this,
                            "Erreur serveur : " + cause.getMessage()
                            + "\nVérifiez que ReservationServer.jar est démarré sur le port " + ReservationServer.PORT + ".",
                            "Erreur Réseau", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    public static void main(String[] args) {
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) {}
        SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
    }
}
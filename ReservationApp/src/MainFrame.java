import java.awt.*;
import java.sql.Date;
import java.sql.Time;
import java.util.List;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

public class MainFrame extends JFrame {
    private Utilisateur user;

    // Dashboard
    private JLabel lblTotalSalles, lblSallesDispo, lblTotalRes, lblMesRes;

    // Réservations
    private JTable tableRes;
    private DefaultTableModel modelRes;
    private TableRowSorter<DefaultTableModel> sorterRes;
    private JTextField txtSearch, txtIdSalle, txtDate, txtDebut, txtFin, txtMotif;
    private JComboBox<String> cbStatut;

    // Admin Salles
    private JTable tableSalles;
    private DefaultTableModel modelSalles;
    private JTextField txtSalleNom, txtSalleType, txtSalleCap;
    private JCheckBox chkSalleDispo;

    public MainFrame() throws Exception {
        this.user = ReservationClient.getInstance().getCurrentUser();
        setTitle("Gestion des Réservations - " + user.getNom() + " (" + user.getRole() + ")");
        setSize(1050, 680);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("1. Tableau de Bord", buildDashboardPanel());
        tabs.addTab("2. Gestion des Réservations", buildReservationsPanel());

        if ("admin".equalsIgnoreCase(user.getRole())) {
            tabs.addTab("3. Administration des Salles", buildAdminSallesPanel());
        }

        add(tabs);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                try {
                    ReservationClient.getInstance().close();
                } catch (Exception ignored) {}
            }
        });
        refreshAllData();
    }

    private void refreshAllData() {
        loadStatsAsync();
        loadReservationsAsync();
        if ("admin".equalsIgnoreCase(user.getRole())) {
            loadSallesAsync();
        }
    }

    // --- ONGLET 1 : TABLEAU DE BORD ---
    private JPanel buildDashboardPanel() {
        JPanel p = new JPanel(new BorderLayout(15, 15));
        p.setBorder(BorderFactory.createEmptyBorder(25, 25, 25, 25));

        JPanel grid = new JPanel(new GridLayout(2, 2, 20, 20));
        lblTotalSalles = createCard(grid, "Total des Salles", new Color(41, 128, 185));
        lblSallesDispo = createCard(grid, "Salles Disponibles", new Color(39, 174, 96));
        lblTotalRes = createCard(grid, "Réservations Actives", new Color(142, 68, 173));
        lblMesRes = createCard(grid, "Mes Réservations", new Color(211, 84, 0));
        p.add(grid, BorderLayout.CENTER);

        JButton btnRefresh = new JButton("Actualiser les statistiques");
        btnRefresh.addActionListener(e -> loadStatsAsync());
        p.add(btnRefresh, BorderLayout.SOUTH);
        return p;
    }

    private JLabel createCard(JPanel parent, String title, Color bg) {
        JPanel card = new JPanel(new BorderLayout());
        card.setBackground(bg);
        card.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        JLabel t = new JLabel(title);
        t.setForeground(Color.WHITE);
        t.setFont(new Font("Segoe UI", Font.PLAIN, 16));
        JLabel v = new JLabel("0", SwingConstants.RIGHT);
        v.setForeground(Color.WHITE);
        v.setFont(new Font("Segoe UI", Font.BOLD, 36));
        card.add(t, BorderLayout.NORTH);
        card.add(v, BorderLayout.SOUTH);
        parent.add(card);
        return v;
    }

    private void loadStatsAsync() {
        new SwingWorker<Response, Void>() {
            @Override
            protected Response doInBackground() throws Exception {
                Request req = new Request("GET_STATS");
                req.put("idUtilisateur", user.getId());
                return ReservationClient.getInstance().send(req);
            }
            @Override
            protected void done() {
                try {
                    Response res = get();
                    if (res.isSuccess()) {
                        int[] s = (int[]) res.getData();
                        lblTotalSalles.setText(String.valueOf(s[0]));
                        lblSallesDispo.setText(String.valueOf(s[1]));
                        lblTotalRes.setText(String.valueOf(s[2]));
                        lblMesRes.setText(String.valueOf(s[3]));
                    }
                } catch (Exception ex) { showNetworkError(ex); }
            }
        }.execute();
    }

    // --- ONGLET 2 : RÉSERVATIONS (JTable + Recherche + CRUD + Fichiers) ---
    private JPanel buildReservationsPanel() {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        // Recherche
        JPanel top = new JPanel(new BorderLayout(10, 10));
        top.add(new JLabel("Rechercher : "), BorderLayout.WEST);
        txtSearch = new JTextField();
        top.add(txtSearch, BorderLayout.CENTER);
        JButton btnReload = new JButton("Rafraîchir");
        btnReload.addActionListener(e -> loadReservationsAsync());
        top.add(btnReload, BorderLayout.EAST);
        p.add(top, BorderLayout.NORTH);

        // JTable
        String[] cols = {"ID", "ID User", "ID Salle", "Date", "Début", "Fin", "Motif", "Statut"};
        modelRes = new DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };
        tableRes = new JTable(modelRes);
        sorterRes = new TableRowSorter<>(modelRes);
        tableRes.setRowSorter(sorterRes);

        txtSearch.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { filter(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { filter(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { filter(); }
            private void filter() {
                String q = txtSearch.getText().trim();
                sorterRes.setRowFilter(q.isEmpty() ? null : RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(q)));
            }
        });

        tableRes.getSelectionModel().addListSelectionListener(e -> {
            int row = tableRes.getSelectedRow();
            if (row >= 0) {
                int m = tableRes.convertRowIndexToModel(row);
                txtIdSalle.setText(modelRes.getValueAt(m, 2).toString());
                txtDate.setText(modelRes.getValueAt(m, 3).toString());
                txtDebut.setText(modelRes.getValueAt(m, 4).toString());
                txtFin.setText(modelRes.getValueAt(m, 5).toString());
                txtMotif.setText(String.valueOf(modelRes.getValueAt(m, 6)));
                cbStatut.setSelectedItem(modelRes.getValueAt(m, 7).toString());
            }
        });
        p.add(new JScrollPane(tableRes), BorderLayout.CENTER);

        // Formulaire + Boutons
        JPanel south = new JPanel(new BorderLayout(8, 8));
        JPanel form = new JPanel(new GridLayout(2, 6, 8, 8));
        form.add(new JLabel("ID Salle :")); txtIdSalle = new JTextField("1"); form.add(txtIdSalle);
        form.add(new JLabel("Date (YYYY-MM-DD) :")); txtDate = new JTextField("2026-12-10"); form.add(txtDate);
        form.add(new JLabel("Début (HH:MM:SS) :")); txtDebut = new JTextField("10:00:00"); form.add(txtDebut);
        form.add(new JLabel("Fin (HH:MM:SS) :")); txtFin = new JTextField("12:00:00"); form.add(txtFin);
        form.add(new JLabel("Motif :")); txtMotif = new JTextField("Cours / Réunion"); form.add(txtMotif);
        form.add(new JLabel("Statut :")); cbStatut = new JComboBox<>(new String[]{"confirmee", "en_attente", "annulee"}); form.add(cbStatut);
        south.add(form, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton btnAdd = new JButton("Ajouter");
        JButton btnUpd = new JButton("Modifier");
        JButton btnCancel = new JButton("Annuler");
        JButton btnDel = new JButton("Supprimer");
        JButton btnCsv = new JButton("Export CSV");
        JButton btnSaveBin = new JButton("Sauvegarde Binaire");
        JButton btnLoadBin = new JButton("Lire Binaire");

        btnAdd.addActionListener(e -> sendReservationAction("ADD_RES"));
        btnUpd.addActionListener(e -> sendReservationAction("UPDATE_RES"));
        btnCancel.addActionListener(e -> sendIdAction("CANCEL_RES"));
        btnDel.addActionListener(e -> sendIdAction("DELETE_RES"));
        btnCsv.addActionListener(e -> exportCsvFromTable());
        btnSaveBin.addActionListener(e -> saveBinaryFromTable());
        btnLoadBin.addActionListener(e -> readBinaryFile());

        actions.add(btnAdd); actions.add(btnUpd); actions.add(btnCancel); actions.add(btnDel);
        actions.add(btnCsv); actions.add(btnSaveBin); actions.add(btnLoadBin);
        south.add(actions, BorderLayout.SOUTH);

        p.add(south, BorderLayout.SOUTH);
        return p;
    }

    private void loadReservationsAsync() {
        new SwingWorker<Response, Void>() {
            @Override
            protected Response doInBackground() throws Exception {
                Request req = "admin".equalsIgnoreCase(user.getRole()) ? new Request("ALL_RES") : new Request("MY_RES");
                req.put("idUtilisateur", user.getId());
                return ReservationClient.getInstance().send(req);
            }
            @Override
            @SuppressWarnings("unchecked")
            protected void done() {
                try {
                    Response res = get();
                    if (res.isSuccess()) {
                        modelRes.setRowCount(0);
                        for (Reservation r : (List<Reservation>) res.getData()) {
                            modelRes.addRow(new Object[]{
                                r.getId(), r.getIdUtilisateur(), r.getIdSalle(),
                                r.getDate(), r.getHeureDebut(), r.getHeureFin(), r.getMotif(), r.getStatut()
                            });
                        }
                    }
                } catch (Exception ex) { showNetworkError(ex); }
            }
        }.execute();
    }

    private void sendReservationAction(String action) {
        try {
            int idRes = 0;
            if ("UPDATE_RES".equals(action)) {
                int row = tableRes.getSelectedRow();
                if (row < 0) { JOptionPane.showMessageDialog(this, "Sélectionnez une ligne."); return; }
                idRes = (int) modelRes.getValueAt(tableRes.convertRowIndexToModel(row), 0);
            }
            Reservation r = new Reservation(
                idRes, user.getId(),
                Integer.parseInt(txtIdSalle.getText().trim()),
                Date.valueOf(txtDate.getText().trim()),
                Time.valueOf(txtDebut.getText().trim()),
                Time.valueOf(txtFin.getText().trim()),
                txtMotif.getText().trim(),
                (String) cbStatut.getSelectedItem()
            );

            new SwingWorker<Response, Void>() {
                @Override
                protected Response doInBackground() throws Exception {
                    Request req = new Request(action);
                    req.put("reservation", r);
                    return ReservationClient.getInstance().send(req);
                }
                @Override
                protected void done() {
                    try {
                        Response res = get();
                        JOptionPane.showMessageDialog(MainFrame.this, res.getMessage());
                        if (res.isSuccess()) refreshAllData();
                    } catch (Exception ex) { showNetworkError(ex); }
                }
            }.execute();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Format invalide (Date: YYYY-MM-DD, Heure: HH:MM:SS).");
        }
    }

    private void sendIdAction(String action) {
        int row = tableRes.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this, "Sélectionnez une réservation."); return; }
        int idRes = (int) modelRes.getValueAt(tableRes.convertRowIndexToModel(row), 0);

        new SwingWorker<Response, Void>() {
            @Override
            protected Response doInBackground() throws Exception {
                Request req = new Request(action);
                req.put("idReservation", idRes);
                return ReservationClient.getInstance().send(req);
            }
            @Override
            protected void done() {
                try {
                    Response res = get();
                    JOptionPane.showMessageDialog(MainFrame.this, res.getMessage());
                    if (res.isSuccess()) refreshAllData();
                } catch (Exception ex) { showNetworkError(ex); }
            }
        }.execute();
    }

    private List<Reservation> extractListFromTable() {
        List<Reservation> list = new java.util.ArrayList<>();
        for (int i = 0; i < modelRes.getRowCount(); i++) {
            list.add(new Reservation(
                (int) modelRes.getValueAt(i, 0),
                (int) modelRes.getValueAt(i, 1),
                (int) modelRes.getValueAt(i, 2),
                Date.valueOf(modelRes.getValueAt(i, 3).toString()),
                Time.valueOf(modelRes.getValueAt(i, 4).toString()),
                Time.valueOf(modelRes.getValueAt(i, 5).toString()),
                String.valueOf(modelRes.getValueAt(i, 6)),
                String.valueOf(modelRes.getValueAt(i, 7))
            ));
        }
        return list;
    }

    private void exportCsvFromTable() {
        boolean ok = FileManager.exportCSV(extractListFromTable(), "reservations_export.csv");
        JOptionPane.showMessageDialog(this, ok ? "Fichier reservations_export.csv généré !" : "Erreur CSV.");
    }

    private void saveBinaryFromTable() {
        boolean ok = FileManager.saveBinary(extractListFromTable(), "reservations.dat");
        JOptionPane.showMessageDialog(this, ok ? "Sauvegardé dans reservations.dat !" : "Erreur binaire.");
    }

    private void readBinaryFile() {
        List<Reservation> list = FileManager.loadBinary("reservations.dat");
        StringBuilder sb = new StringBuilder("Contenu de reservations.dat :\n\n");
        for (Reservation r : list) sb.append(r).append("\n");
        JOptionPane.showMessageDialog(this, list.isEmpty() ? "Aucune donnée binaire." : sb.toString());
    }

    // --- ONGLET 3 : ADMIN SALLES (nom, type, capacite, disponible) ---
    private JPanel buildAdminSallesPanel() {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        modelSalles = new DefaultTableModel(new String[]{"ID", "Nom", "Type", "Capacité", "Disponible"}, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };
        tableSalles = new JTable(modelSalles);
        tableSalles.getSelectionModel().addListSelectionListener(e -> {
            int row = tableSalles.getSelectedRow();
            if (row >= 0) {
                txtSalleNom.setText(modelSalles.getValueAt(row, 1).toString());
                txtSalleType.setText(modelSalles.getValueAt(row, 2).toString());
                txtSalleCap.setText(modelSalles.getValueAt(row, 3).toString());
                chkSalleDispo.setSelected((boolean) modelSalles.getValueAt(row, 4));
            }
        });
        p.add(new JScrollPane(tableSalles), BorderLayout.CENTER);

        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        form.add(new JLabel("Nom :")); txtSalleNom = new JTextField(10); form.add(txtSalleNom);
        form.add(new JLabel("Type :")); txtSalleType = new JTextField(12); form.add(txtSalleType);
        form.add(new JLabel("Capacité :")); txtSalleCap = new JTextField(5); form.add(txtSalleCap);
        chkSalleDispo = new JCheckBox("Disponible", true); form.add(chkSalleDispo);

        JButton btnAddS = new JButton("Ajouter");
        JButton btnUpdS = new JButton("Modifier");
        JButton btnDelS = new JButton("Supprimer");

        btnAddS.addActionListener(e -> sendSalleAction("ADD_SALLE"));
        btnUpdS.addActionListener(e -> sendSalleAction("UPDATE_SALLE"));
        btnDelS.addActionListener(e -> deleteSalleAction());

        form.add(btnAddS); form.add(btnUpdS); form.add(btnDelS);
        p.add(form, BorderLayout.SOUTH);
        return p;
    }

    private void loadSallesAsync() {
        new SwingWorker<Response, Void>() {
            @Override
            protected Response doInBackground() throws Exception {
                return ReservationClient.getInstance().send(new Request("GET_ALL_SALLES"));
            }
            @Override
            @SuppressWarnings("unchecked")
            protected void done() {
                try {
                    Response res = get();
                    if (res.isSuccess()) {
                        modelSalles.setRowCount(0);
                        for (Salle s : (List<Salle>) res.getData()) {
                            modelSalles.addRow(new Object[]{s.getId(), s.getNom(), s.getType(), s.getCapacite(), s.isDisponible()});
                        }
                    }
                } catch (Exception ex) { showNetworkError(ex); }
            }
        }.execute();
    }

    private void sendSalleAction(String action) {
        try {
            int id = 0;
            if ("UPDATE_SALLE".equals(action)) {
                int row = tableSalles.getSelectedRow();
                if (row < 0) { JOptionPane.showMessageDialog(this, "Sélectionnez une salle."); return; }
                id = (int) modelSalles.getValueAt(row, 0);
            }
            Salle s = new Salle(id, txtSalleNom.getText().trim(), txtSalleType.getText().trim(),
                    Integer.parseInt(txtSalleCap.getText().trim()), chkSalleDispo.isSelected());

            new SwingWorker<Response, Void>() {
                @Override
                protected Response doInBackground() throws Exception {
                    Request req = new Request(action);
                    req.put("salle", s);
                    return ReservationClient.getInstance().send(req);
                }
                @Override
                protected void done() {
                    try {
                        Response res = get();
                        JOptionPane.showMessageDialog(MainFrame.this, res.getMessage());
                        if (res.isSuccess()) refreshAllData();
                    } catch (Exception ex) { showNetworkError(ex); }
                }
            }.execute();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Saisie invalide pour la salle.");
        }
    }

    private void deleteSalleAction() {
        int row = tableSalles.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this, "Sélectionnez une salle."); return; }
        int idSalle = (int) modelSalles.getValueAt(row, 0);

        new SwingWorker<Response, Void>() {
            @Override
            protected Response doInBackground() throws Exception {
                Request req = new Request("DELETE_SALLE");
                req.put("idSalle", idSalle);
                return ReservationClient.getInstance().send(req);
            }
            @Override
            protected void done() {
                try {
                    Response res = get();
                    JOptionPane.showMessageDialog(MainFrame.this, res.getMessage());
                    if (res.isSuccess()) refreshAllData();
                } catch (Exception ex) { showNetworkError(ex); }
            }
        }.execute();
    }

    private void showNetworkError(Exception ex) {
        String msg = (ex.getCause() != null) ? ex.getCause().getMessage() : ex.getMessage();
        JOptionPane.showMessageDialog(this, "Connexion perdue avec le serveur :\n" + msg, "Erreur Réseau", JOptionPane.ERROR_MESSAGE);
    }
}
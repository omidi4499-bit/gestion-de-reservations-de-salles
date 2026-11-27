package local.roomreserve.client;

import local.roomreserve.common.*;
import local.roomreserve.logging.AuditLogger;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.regex.Pattern;

public final class DesktopClient {
    private final ReservationClient client = new ReservationClient();
    private final JFrame frame = new JFrame("Room Reservation");
    private final JLabel notice = new JLabel("Sign in to continue.");
    private UserDto currentUser;
    private RoomDto[] roomData = new RoomDto[0];
    private ReservationDto[] reservationData = new ReservationDto[0];
    private JTable roomsTable;
    private JTable adminRoomsTable;
    private JTable reservationsTable;
    private DefaultTableModel roomModel;
    private DefaultTableModel adminRoomModel;
    private DefaultTableModel reservationModel;
    private TableRowSorter<DefaultTableModel> reservationSorter;
    private JLabel reservationCount;
    private JLabel pendingCount;
    private JLabel roomCount;
    private JLabel availableRoomCount;
    private JPanel workspace;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new DesktopClient().show());
    }

    private void show() {
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.setMinimumSize(new Dimension(780, 500));
        frame.setSize(980, 650);
        frame.setLocationRelativeTo(null);
        frame.setLayout(new BorderLayout(12, 12));
        frame.add(new JLabel("  ROOM RESERVATION", SwingConstants.LEFT), BorderLayout.NORTH);
        frame.add(notice, BorderLayout.SOUTH);
        showSignIn();
        frame.setVisible(true);
    }

    private void showSignIn() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createTitledBorder("Sign in or create a regular user account"));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(8, 8, 8, 8);
        c.anchor = GridBagConstraints.WEST;
        JTextField email = new JTextField(22);
        JPasswordField password = new JPasswordField(22);
        c.gridx = 0; c.gridy = 0; form.add(new JLabel("Email"), c);
        c.gridx = 1; form.add(email, c);
        c.gridx = 0; c.gridy = 1; form.add(new JLabel("Password (10+ characters)"), c);
        c.gridx = 1; form.add(password, c);
        JButton signIn = new JButton("Sign in");
        JButton register = new JButton("Register");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(signIn); buttons.add(register);
        c.gridx = 1; c.gridy = 2; form.add(buttons, c);
        signIn.addActionListener(e -> authenticate(email, password, false, signIn, register));
        register.addActionListener(e -> authenticate(email, password, true, signIn, register));
        JPanel wrapper = new JPanel(new GridBagLayout());
        wrapper.add(form);
        replaceCenter(wrapper);
    }

    private void authenticate(JTextField email, JPasswordField password, boolean register,
                              JButton signIn, JButton create) {
        String accountEmail = email.getText().trim();
        char[] secret = password.getPassword();
        if (!isValidEmail(accountEmail) || secret.length == 0) {
            java.util.Arrays.fill(secret, '\0');
            notice.setText("Enter a valid email address and password.");
            return;
        }
        signIn.setEnabled(false); create.setEnabled(false);
        notice.setText(register ? "Creating account…" : "Signing in…");
        Request request = new Request(register ? "register" : "login");
        request.username = accountEmail;
        request.password = new String(secret);
        java.util.Arrays.fill(secret, '\0');
        background(() -> checked(client.call(request)), response -> {
            currentUser = response.user;
            notice.setText("Signed in as " + currentUser.name + " (" + currentUser.role + ").");
            showWorkspace();
            refreshRooms();
            refreshReservations();
        }, error -> {
            signIn.setEnabled(true); create.setEnabled(true);
            password.setText("");
            notice.setText(error);
        });
    }

    private void showWorkspace() {
        JTabbedPane tabs = new JTabbedPane();
        roomModel = model("ID", "Room", "Capacity", "Available");
        roomsTable = new JTable(roomModel);
        adminRoomModel = model("ID", "Room", "Capacity", "Available");
        adminRoomsTable = new JTable(adminRoomModel);
        reservationModel = reservationModel();
        reservationsTable = new JTable(reservationModel);
        tabs.addTab("Dashboard", dashboardPanel());
        tabs.addTab("Rooms", roomPanel());
        tabs.addTab("My reservations", reservationPanel());
        if (isAdmin()) tabs.addTab("Room administration", adminRoomPanel());
        JButton signOut = new JButton("Sign out");
        signOut.addActionListener(e -> {
            client.signOut(); currentUser = null; roomData = new RoomDto[0]; reservationData = new ReservationDto[0];
            showSignIn(); notice.setText("Signed out.");
        });
        JPanel top = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        top.add(new JLabel(currentUser.name + "  "));
        top.add(signOut);
        workspace = new JPanel(new BorderLayout(6, 6));
        workspace.add(top, BorderLayout.NORTH);
        workspace.add(tabs, BorderLayout.CENTER);
        replaceCenter(workspace);
    }

    private JPanel roomPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        panel.add(new JLabel("Rooms and availability"), BorderLayout.NORTH);
        panel.add(new JScrollPane(roomsTable), BorderLayout.CENTER);
        JButton refresh = new JButton("Refresh rooms");
        refresh.addActionListener(e -> refreshRooms());
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        controls.add(refresh);
        panel.add(controls, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel dashboardPanel() {
        JPanel cards = new JPanel(new GridLayout(2, 2, 12, 12));
        cards.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        reservationCount = new JLabel("0", SwingConstants.CENTER);
        pendingCount = new JLabel("0", SwingConstants.CENTER);
        roomCount = new JLabel("0", SwingConstants.CENTER);
        availableRoomCount = new JLabel("0", SwingConstants.CENTER);
        cards.add(metricCard("My reservations", reservationCount));
        cards.add(metricCard("Pending reservations", pendingCount));
        cards.add(metricCard("Rooms", roomCount));
        cards.add(metricCard("Available rooms", availableRoomCount));
        updateDashboardStats();
        return cards;
    }

    private JPanel metricCard(String title, JLabel value) {
        JPanel card = new JPanel(new BorderLayout(4, 8));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEtchedBorder(),
                BorderFactory.createEmptyBorder(18, 12, 18, 12)));
        JLabel heading = new JLabel(title, SwingConstants.CENTER);
        value.setFont(value.getFont().deriveFont(Font.BOLD, 28f));
        card.add(heading, BorderLayout.NORTH);
        card.add(value, BorderLayout.CENTER);
        return card;
    }

    private JPanel reservationPanel() {
        reservationSorter = new TableRowSorter<>(reservationModel);
        reservationsTable.setRowSorter(reservationSorter);
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        JTextField search = new JTextField(24);
        JPanel searchPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        searchPanel.add(new JLabel("Search reservations"));
        searchPanel.add(search);
        panel.add(searchPanel, BorderLayout.NORTH);
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) { filterReservations(search.getText()); }
            @Override
            public void removeUpdate(DocumentEvent e) { filterReservations(search.getText()); }
            @Override
            public void changedUpdate(DocumentEvent e) { filterReservations(search.getText()); }
        });
        panel.add(new JScrollPane(reservationsTable), BorderLayout.CENTER);
        JButton create = new JButton("New reservation");
        JButton edit = new JButton("Edit selected");
        JButton cancel = new JButton("Cancel selected");
        JButton delete = new JButton("Delete selected");
        JButton refresh = new JButton("Refresh");
        JButton export = new JButton("Export CSV");
        JButton saveBinary = new JButton("Save binary");
        JButton loadBinary = new JButton("Load binary");
        create.addActionListener(e -> editReservation(null));
        edit.addActionListener(e -> editReservation(selectedReservation()));
        cancel.addActionListener(e -> cancelSelected());
        delete.addActionListener(e -> deleteSelected());
        refresh.addActionListener(e -> refreshReservations());
        export.addActionListener(e -> exportReservations());
        saveBinary.addActionListener(e -> saveBinaryReservations());
        loadBinary.addActionListener(e -> loadBinaryReservations());
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        controls.add(create); controls.add(edit); controls.add(cancel); controls.add(refresh);
        controls.add(export); controls.add(saveBinary); controls.add(loadBinary);
        if (isAdmin()) controls.add(delete);
        panel.add(controls, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel adminRoomPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton add = new JButton("Add room");
        JButton edit = new JButton("Edit selected");
        JButton remove = new JButton("Delete selected");
        add.addActionListener(e -> editRoom(null));
        edit.addActionListener(e -> editRoom(selectedRoom()));
        remove.addActionListener(e -> deleteRoom());
        controls.add(add); controls.add(edit); controls.add(remove);
        panel.add(new JScrollPane(adminRoomsTable), BorderLayout.CENTER);
        panel.add(controls, BorderLayout.SOUTH);
        return panel;
    }

    private void refreshRooms() {
        background(() -> {
            Reponse response = checked(client.call(new Request("listRooms")));
            return response.rooms == null ? new RoomDto[0] : response.rooms;
        }, data -> {
            roomData = data;
            roomModel.setRowCount(0);
            adminRoomModel.setRowCount(0);
            for (RoomDto r : data) {
                Object[] row = {r.id, r.type, r.capacity, r.available ? "Yes" : "No"};
                roomModel.addRow(row);
                adminRoomModel.addRow(row);
            }
            updateDashboardStats();
            notice.setText(data.length + " room(s) loaded.");
        }, this::showError);
    }

    private void refreshReservations() {
        background(() -> {
            Reponse response = checked(client.call(new Request("listReservations")));
            return response.reservations == null ? new ReservationDto[0] : response.reservations;
        }, data -> {
            reservationData = data;
            reservationModel.setRowCount(0);
            for (ReservationDto r : data) reservationModel.addRow(new Object[]{
                    r.id, r.roomName, r.date, r.startTime, r.endTime, r.status, r.reason});
            updateDashboardStats();
            notice.setText(data.length + " reservation(s) loaded.");
        }, this::showError);
    }

    private void editRoom(RoomDto existing) {
        JTextField type = new JTextField(existing == null ? "" : existing.type, 18);
        JSpinner capacity = new JSpinner(new SpinnerNumberModel(existing == null ? 1 : existing.capacity, 1, 10000, 1));
        JCheckBox available = new JCheckBox("Available", existing == null || existing.available);
        JPanel fields = new JPanel(new GridLayout(0, 2, 8, 8));
        fields.add(new JLabel("Room type")); fields.add(type);
        fields.add(new JLabel("Capacity")); fields.add(capacity);
        fields.add(new JLabel("")); fields.add(available);
        if (JOptionPane.showConfirmDialog(frame, fields, existing == null ? "Add room" : "Edit room",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        RoomDto room = new RoomDto(existing == null ? 0 : existing.id, type.getText(),
                (Integer) capacity.getValue(), available.isSelected());
        Request request = new Request("saveRoom"); request.room = room;
        background(() -> checked(client.call(request)), r -> refreshRooms(), this::showError);
    }

    private void deleteRoom() {
        RoomDto room = selectedRoom();
        if (room == null) { notice.setText("Select a room first."); return; }
        if (JOptionPane.showConfirmDialog(frame, "Delete " + room.type + "?", "Confirm deletion",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        Request request = new Request("deleteRoom"); request.id = room.id;
        background(() -> checked(client.call(request)), r -> refreshRooms(), this::showError);
    }

    private void editReservation(ReservationDto existing) {
        if (existing == null && !isAdmin() && java.util.Arrays.stream(roomData).noneMatch(r -> r.available)) {
            notice.setText("No rooms are currently available.");
            return;
        }
        JComboBox<RoomDto> roomBox = new JComboBox<>();
        for (RoomDto room : roomData) if (room.available || (existing != null && room.id == existing.roomId)) roomBox.addItem(room);
        roomBox.setRenderer((list, value, index, selected, focus) ->
                new JLabel(value == null ? "No room available" : value.type + " (capacity " + value.capacity + ")"));
        JTextField date = new JTextField(existing == null ? LocalDate.now().toString() : existing.date, 12);
        JTextField start = new JTextField(existing == null ? "09:00" : existing.startTime, 8);
        JTextField end = new JTextField(existing == null ? "10:00" : existing.endTime, 8);
        JTextField reason = new JTextField(existing == null ? "" : nullToEmpty(existing.reason), 20);
        JComboBox<String> status = new JComboBox<>(new String[]{"en_attente", "approuvée", "annulée", "terminée", "refusée"});
        if (existing != null && existing.status != null) status.setSelectedItem(existing.status);
        JPanel fields = new JPanel(new GridLayout(0, 2, 8, 8));
        fields.add(new JLabel("Room")); fields.add(roomBox);
        fields.add(new JLabel("Date (yyyy-mm-dd)")); fields.add(date);
        fields.add(new JLabel("Start (HH:mm)")); fields.add(start);
        fields.add(new JLabel("End (HH:mm)")); fields.add(end);
        fields.add(new JLabel("Reason")); fields.add(reason);
        if (existing != null && isAdmin()) { fields.add(new JLabel("Status")); fields.add(status); }
        if (roomBox.getItemCount() == 0) { showError("No available room."); return; }
        if (JOptionPane.showConfirmDialog(frame, fields, existing == null ? "New reservation" : "Edit reservation",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        try {
            LocalDate.parse(date.getText().trim());
            LocalTime.parse(start.getText().trim());
            LocalTime.parse(end.getText().trim());
            RoomDto room = (RoomDto) roomBox.getSelectedItem();
            ReservationDto reservation = new ReservationDto();
            reservation.id = existing == null ? 0 : existing.id;
            reservation.roomId = room.id;
            reservation.date = date.getText().trim();
            reservation.startTime = LocalTime.parse(start.getText().trim()).withSecond(0).toString();
            reservation.endTime = LocalTime.parse(end.getText().trim()).withSecond(0).toString();
            reservation.reason = reason.getText().trim();
            reservation.status = existing != null && isAdmin() ? (String) status.getSelectedItem()
                    : existing == null ? "en_attente" : existing.status;
            Request request = new Request(existing == null ? "createReservation" : "updateReservation");
            request.reservation = reservation;
            background(() -> checked(client.call(request)), r -> refreshReservations(), this::showError);
        } catch (RuntimeException ex) {
            showError("Use a valid date and time; start time must be before end time.");
        }
    }

    private void cancelSelected() {
        ReservationDto reservation = selectedReservation();
        if (reservation == null) { notice.setText("Select a reservation first."); return; }
        if (JOptionPane.showConfirmDialog(frame, "Cancel reservation " + reservation.id + "?",
                "Confirm cancellation", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        Request request = new Request("cancelReservation"); request.id = reservation.id;
        background(() -> checked(client.call(request)), r -> refreshReservations(), this::showError);
    }

    private void deleteSelected() {
        ReservationDto reservation = selectedReservation();
        if (reservation == null) { notice.setText("Select a reservation first."); return; }
        if (JOptionPane.showConfirmDialog(frame, "Permanently delete reservation " + reservation.id + "?",
                "Confirm deletion", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        Request request = new Request("deleteReservation"); request.id = reservation.id;
        background(() -> checked(client.call(request)), r -> refreshReservations(), this::showError);
    }

    private void exportReservations() {
        ReservationDto[] snapshot = reservationData.clone();
        background(() -> ExportManager.exportReservations(snapshot), path -> {
            auditLocalOperation("csv-export", "SUCCESS: exported " + snapshot.length + " reservation(s)");
            notice.setText("CSV exported to " + path);
        }, error -> {
            auditLocalOperation("csv-export", "FAILURE: " + error);
            showError(error);
        });
    }

    private void saveBinaryReservations() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new java.io.File("reservations.bin"));
        if (chooser.showSaveDialog(frame) != JFileChooser.APPROVE_OPTION) return;
        Path file = chooser.getSelectedFile().toPath();
        if (java.nio.file.Files.exists(file) &&
                JOptionPane.showConfirmDialog(frame, "Replace the selected archive?", "Confirm overwrite",
                        JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        ReservationDto[] snapshot = reservationData.clone();
        background(() -> {
            ReservationArchive.save(file, snapshot);
            return file;
        }, saved -> {
            auditLocalOperation("binary-export", "SUCCESS: saved " + snapshot.length + " reservation(s)");
            notice.setText("Binary archive saved to " + saved);
        }, error -> {
            auditLocalOperation("binary-export", "FAILURE: " + error);
            showError(error);
        });
    }

    private void loadBinaryReservations() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Open reservation archive");
        if (chooser.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) return;
        Path file = chooser.getSelectedFile().toPath();
        background(() -> ReservationArchive.load(file), this::showArchivedReservations, error -> {
            auditLocalOperation("binary-import", "FAILURE: " + error);
            showError(error);
        });
    }

    private void showArchivedReservations(ReservationDto[] archive) {
        DefaultTableModel archiveModel = model("ID", "Room", "Date", "Start", "End", "Status", "Reason");
        for (ReservationDto reservation : archive) {
            archiveModel.addRow(new Object[]{reservation.id, reservation.roomName, reservation.date,
                    reservation.startTime, reservation.endTime, reservation.status, reservation.reason});
        }
        JTable table = new JTable(archiveModel);
        table.setAutoCreateRowSorter(true);
        JScrollPane content = new JScrollPane(table);
        content.setPreferredSize(new Dimension(760, 320));
        auditLocalOperation("binary-import", "SUCCESS: loaded " + archive.length + " reservation(s)");
        notice.setText("Loaded " + archive.length + " reservation(s) from the binary archive.");
        JOptionPane.showMessageDialog(frame, content, "Reservation archive", JOptionPane.INFORMATION_MESSAGE);
    }

    private void auditLocalOperation(String operation, String result) {
        try {
            AuditLogger.record(currentUser == null ? "anonymous" : currentUser.name, operation, result);
        } catch (IOException ex) {
            System.err.println("Could not write audit log: " + ex.getClass().getSimpleName());
        }
    }

    private RoomDto selectedRoom() {
        if (adminRoomsTable == null) return null;
        int row = adminRoomsTable.getSelectedRow();
        if (row < 0 || row >= roomData.length) return null;
        int id = ((Number) adminRoomModel.getValueAt(adminRoomsTable.convertRowIndexToModel(row), 0)).intValue();
        for (RoomDto room : roomData) if (room.id == id) return room;
        return null;
    }

    private ReservationDto selectedReservation() {
        if (reservationsTable == null) return null;
        int row = reservationsTable.getSelectedRow();
        if (row < 0) return null;
        int modelRow = reservationsTable.convertRowIndexToModel(row);
        int id = ((Number) reservationModel.getValueAt(modelRow, 0)).intValue();
        for (ReservationDto reservation : reservationData) if (reservation.id == id) return reservation;
        return null;
    }

    private void filterReservations(String query) {
        if (reservationSorter == null) return;
        String value = query.trim();
        reservationSorter.setRowFilter(value.isEmpty()
                ? null
                : RowFilter.regexFilter("(?i)" + Pattern.quote(value)));
    }

    private void updateDashboardStats() {
        if (reservationCount == null) return;
        int pending = 0;
        for (ReservationDto reservation : reservationData) {
            if ("en_attente".equals(reservation.status)) pending++;
        }
        int available = 0;
        for (RoomDto room : roomData) {
            if (room.available) available++;
        }
        reservationCount.setText(Integer.toString(reservationData.length));
        pendingCount.setText(Integer.toString(pending));
        roomCount.setText(Integer.toString(roomData.length));
        availableRoomCount.setText(Integer.toString(available));
    }

    private <T> void background(Work<T> work, java.util.function.Consumer<T> success,
                               java.util.function.Consumer<String> failure) {
        notice.setText("Working…");
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception { return work.run(); }

            @Override
            protected void done() {
                try { success.accept(get()); }
                catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    failure.accept("Operation was interrupted.");
                } catch (java.util.concurrent.ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    failure.accept(cause == null || cause.getMessage() == null
                            ? "Operation failed." : cause.getMessage());
                } catch (java.util.concurrent.CancellationException ex) {
                    failure.accept("Operation was cancelled.");
                }
            }
        }.execute();
    }

    private static Reponse checked(Reponse response) throws IOException {
        if (!response.success) throw new IOException(response.message == null ? "Operation failed." : response.message);
        return response;
    }

    private void showError(String message) {
        notice.setText(message);
        JOptionPane.showMessageDialog(frame, message, "Room Reservation", JOptionPane.WARNING_MESSAGE);
    }

    private void replaceCenter(Component component) {
        Component existing = ((BorderLayout) frame.getLayout()).getLayoutComponent(BorderLayout.CENTER);
        if (existing != null) frame.remove(existing);
        frame.add(component, BorderLayout.CENTER);
        frame.revalidate(); frame.repaint();
    }

    private boolean isAdmin() { return currentUser != null && "admin".equalsIgnoreCase(currentUser.role); }
    private static boolean isValidEmail(String email) {
        return email.length() <= 100 && email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    }
    private static String nullToEmpty(String value) { return value == null ? "" : value; }
    private static DefaultTableModel model(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) { return false; }
        };
    }
    private DefaultTableModel reservationModel() {
        return model("ID", "Room", "Date", "Start", "End", "Status", "Reason");
    }
    @FunctionalInterface private interface Work<T> { T run() throws Exception; }
}

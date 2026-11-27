import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class FileManager {
    private static final String LOG_PATH = "logs.txt";
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // 1. Journalisation dans logs.txt
    public static synchronized void log(String utilisateur, String operation, String resultat) {
        String line = String.format("[%s] Utilisateur: %s | Opération: %s | Résultat: %s",
                LocalDateTime.now().format(FMT), utilisateur, operation, resultat);
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(LOG_PATH, true))) {
            bw.write(line);
            bw.newLine();
        } catch (IOException e) {
            System.err.println("Erreur log : " + e.getMessage());
        }
    }

    // 2. Exportation CSV
    public static boolean exportCSV(List<Reservation> list, String filePath) {
        try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(new FileOutputStream(filePath), "UTF-8"))) {
            pw.println("ID;ID_Utilisateur;ID_Salle;Date;Heure_Debut;Heure_Fin;Motif;Statut");
            for (Reservation r : list) {
                String motif = r.getMotif() != null ? r.getMotif().replace(";", ",") : "";
                pw.printf("%d;%d;%d;%s;%s;%s;%s;%s%n",
                        r.getId(), r.getIdUtilisateur(), r.getIdSalle(),
                        r.getDate(), r.getHeureDebut(), r.getHeureFin(), motif, r.getStatut());
            }
            return true;
        } catch (IOException e) {
            e.printStackTrace();
            return false;
        }
    }

    // 3a. Sauvegarde Binaire (Sérialisation Java)
    public static boolean saveBinary(List<Reservation> list, String filePath) {
        try (ObjectOutputStream oos = new ObjectOutputStream(new FileOutputStream(filePath))) {
            oos.writeObject(new ArrayList<>(list));
            return true;
        } catch (IOException e) {
            e.printStackTrace();
            return false;
        }
    }

    // 3b. Lecture Binaire (Désérialisation Java)
    @SuppressWarnings("unchecked")
    public static List<Reservation> loadBinary(String filePath) {
        File f = new File(filePath);
        if (!f.exists()) return new ArrayList<>();
        try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(f))) {
            return (List<Reservation>) ois.readObject();
        } catch (Exception e) {
            e.printStackTrace();
            return new ArrayList<>();
        }
    }
}
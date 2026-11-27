import java.io.Serializable;
import java.sql.Date;
import java.sql.Time;

public class Reservation implements Serializable {
    private static final long serialVersionUID = 1L;
    private int id;
    private int idUtilisateur;
    private int idSalle;
    private Date date;
    private Time heureDebut;
    private Time heureFin;
    private String motif;
    private String statut;

    public Reservation() {}

    public Reservation(int idUtilisateur, int idSalle, Date date, Time heureDebut, Time heureFin, String motif, String statut) {
        this.idUtilisateur = idUtilisateur;
        this.idSalle = idSalle;
        this.date = date;
        this.heureDebut = heureDebut;
        this.heureFin = heureFin;
        this.motif = motif;
        this.statut = statut;
    }

    public Reservation(int id, int idUtilisateur, int idSalle, Date date, Time heureDebut, Time heureFin, String motif, String statut) {
        this(idUtilisateur, idSalle, date, heureDebut, heureFin, motif, statut);
        this.id = id;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public int getIdUtilisateur() { return idUtilisateur; }
    public void setIdUtilisateur(int idUtilisateur) { this.idUtilisateur = idUtilisateur; }
    public int getIdSalle() { return idSalle; }
    public void setIdSalle(int idSalle) { this.idSalle = idSalle; }
    public Date getDate() { return date; }
    public void setDate(Date date) { this.date = date; }
    public Time getHeureDebut() { return heureDebut; }
    public void setHeureDebut(Time heureDebut) { this.heureDebut = heureDebut; }
    public Time getHeureFin() { return heureFin; }
    public void setHeureFin(Time heureFin) { this.heureFin = heureFin; }
    public String getMotif() { return motif; }
    public void setMotif(String motif) { this.motif = motif; }
    public String getStatut() { return statut; }
    public void setStatut(String statut) { this.statut = statut; }

    @Override
    public String toString() {
        return "Res #" + id + " | Salle=" + idSalle + " | " + date + " [" + heureDebut + "-" + heureFin + "] | " + motif + " (" + statut + ")";
    }
}
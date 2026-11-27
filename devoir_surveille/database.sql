-- Run using MySQL Workbench while connected to a local MySQL Server.
CREATE DATABASE IF NOT EXISTS reservationDB
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE reservationDB;

CREATE TABLE IF NOT EXISTS Utilisateur (
  id INT AUTO_INCREMENT PRIMARY KEY,
  nom VARCHAR(100) NOT NULL,
  motDePasse VARCHAR(255) NOT NULL COMMENT 'PBKDF2 hash; never plaintext',
  role VARCHAR(50) NOT NULL DEFAULT 'utilisateur',
  UNIQUE KEY uq_utilisateur_nom (nom)
) ENGINE=InnoDB;

-- Placeholder accounts are deliberately non-authenticatable; create real test users
-- through the application so passwords are hashed with its PBKDF2 implementation.
INSERT IGNORE INTO Utilisateur (nom, motDePasse, role) VALUES
  ('demo.utilisateur1', '!password-not-configured!', 'utilisateur'),
  ('demo.utilisateur2', '!password-not-configured!', 'utilisateur'),
  ('demo.utilisateur3', '!password-not-configured!', 'utilisateur');

CREATE TABLE IF NOT EXISTS Salle (
  id INT AUTO_INCREMENT PRIMARY KEY,
  type VARCHAR(100) NOT NULL,
  capacite INT NOT NULL,
  disponible BOOLEAN NOT NULL DEFAULT TRUE,
  CONSTRAINT chk_salle_capacite CHECK (capacite > 0),
  KEY ix_salle_disponible (disponible)
) ENGINE=InnoDB;

INSERT INTO Salle (`type`, capacite, disponible)
SELECT 'Salle de réunion', 8, TRUE
WHERE NOT EXISTS (
  SELECT 1 FROM Salle WHERE `type` = 'Salle de réunion' AND capacite = 8
);
INSERT INTO Salle (`type`, capacite, disponible)
SELECT 'Salle de conférence', 30, TRUE
WHERE NOT EXISTS (
  SELECT 1 FROM Salle WHERE `type` = 'Salle de conférence' AND capacite = 30
);
INSERT INTO Salle (`type`, capacite, disponible)
SELECT 'Salle informatique', 20, TRUE
WHERE NOT EXISTS (
  SELECT 1 FROM Salle WHERE `type` = 'Salle informatique' AND capacite = 20
);

CREATE TABLE IF NOT EXISTS Reservation (
  id INT AUTO_INCREMENT PRIMARY KEY,
  idUtilisateur INT NOT NULL,
  idSalle INT NOT NULL,
  `date` DATE NOT NULL,
  heureDebut TIME NOT NULL,
  heureFin TIME NOT NULL,
  motif TEXT,
  statut VARCHAR(50) NOT NULL DEFAULT 'en_attente',
  CONSTRAINT fk_reservation_utilisateur FOREIGN KEY (idUtilisateur)
    REFERENCES Utilisateur(id) ON DELETE CASCADE,
  CONSTRAINT fk_reservation_salle FOREIGN KEY (idSalle)
    REFERENCES Salle(id),
  CONSTRAINT chk_reservation_times CHECK (heureDebut < heureFin),
  KEY ix_reservation_user_date (idUtilisateur, `date`),
  KEY ix_reservation_room_date_status (idSalle, `date`, statut)
) ENGINE=InnoDB;

CREATE DATABASE IF NOT EXISTS reservationdb CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE reservationdb;

-- 1. Table Utilisateur (id, nom, email, motDePasse, role)
CREATE TABLE Utilisateur (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nom VARCHAR(100) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    motDePasse VARCHAR(255) NOT NULL,
    role VARCHAR(50) NOT NULL DEFAULT 'utilisateur'
) ENGINE=InnoDB;

-- 2. Table Salle (id, nom, type, capacite, disponible)
CREATE TABLE Salle (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nom VARCHAR(100) NOT NULL,
    type VARCHAR(100) NOT NULL,
    capacite INT NOT NULL,
    disponible BOOLEAN NOT NULL DEFAULT TRUE
) ENGINE=InnoDB;

-- 3. Table Reservation (id, idUtilisateur, idSalle, date, heureDebut, heureFin, motif, statut)
CREATE TABLE Reservation (
    id INT AUTO_INCREMENT PRIMARY KEY,
    idUtilisateur INT NOT NULL,
    idSalle INT NOT NULL,
    date DATE NOT NULL,
    heureDebut TIME NOT NULL,
    heureFin TIME NOT NULL,
    motif TEXT,
    statut VARCHAR(50) NOT NULL DEFAULT 'confirmee',
    CONSTRAINT chk_reservation_horaire CHECK (heureDebut < heureFin),
    FOREIGN KEY (idUtilisateur) REFERENCES Utilisateur(id) ON DELETE CASCADE,
    FOREIGN KEY (idSalle) REFERENCES Salle(id) ON DELETE CASCADE,
    INDEX idx_reservation_creneau (idSalle, date, statut, heureDebut, heureFin)
) ENGINE=InnoDB;

-- Insertion d'utilisateurs de test
INSERT INTO Utilisateur (nom, email, motDePasse, role) VALUES
('Admin Principal', 'admin@ecole.ma', 'admin123', 'admin'),
('Youssef Alami', 'youssef@ecole.ma', 'pass1234', 'utilisateur'),
('Salma Bennani', 'salma@ecole.ma', 'salma2026', 'utilisateur'),
('Karim Tazi', 'karim@ecole.ma', 'karim789', 'utilisateur');

-- Insertion de salles de test
INSERT INTO Salle (nom, type, capacite, disponible) VALUES
('Salle A1', 'Salle de réunion', 15, TRUE),
('Amphi Ibn Battouta', 'Amphithéâtre', 120, TRUE),
('Labo Info 1', 'Salle informatique', 25, TRUE),
('Salle B2', 'Salle de conférence', 50, FALSE);
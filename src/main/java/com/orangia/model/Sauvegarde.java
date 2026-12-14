package com.orangia.model;

import java.time.OffsetDateTime;

public record Sauvegarde(Long id, String nomFichier, String cheminFichier, String type, String etat,
                         Long tailleOctets, OffsetDateTime dateDebut, OffsetDateTime dateFin,
                         String messageErreur, Long declencheePar) {
    public enum Type { AUTOMATIQUE, MANUELLE }
    public enum Etat { EN_COURS, REUSSIE, ECHOUEE }
}

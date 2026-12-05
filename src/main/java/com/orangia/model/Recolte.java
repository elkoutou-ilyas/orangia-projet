package com.orangia.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * Récolte d'une parcelle (table RECOLTE).
 *
 * <p>{@code quantiteKg} correspond à la colonne SQL {@code quantite_kg},
 * conformément à la convention déjà utilisée par {@code Expedition}. Le motif
 * d'annulation correspond à la colonne réelle {@code motif_annulation} ; il est
 * obligatoire lorsque le statut vaut ANNULEE. Les colonnes réelles
 * {@code annule_par} et {@code date_annulation} sont exposées par
 * {@code annulePar} et {@code dateAnnulation}.</p>
 */
public class Recolte {

    private Long idRecolte;
    private Parcelle parcelle;
    private String reference;
    private LocalDate dateRecolte;
    private BigDecimal quantiteKg;
    private String qualite;
    private String statut;
    private String observation;
    private String motifAnnulation;
    private Long annulePar;
    private OffsetDateTime dateAnnulation;
    private Utilisateur utilisateurCreateur;

    public Recolte() {
    }

    public Recolte(Long idRecolte, Parcelle parcelle, String reference,
                   LocalDate dateRecolte, BigDecimal quantiteKg,
                   String qualite, String statut, String observation,
                   String motifAnnulation, Utilisateur utilisateurCreateur) {
        this.idRecolte = idRecolte;
        this.parcelle = parcelle;
        this.reference = reference;
        this.dateRecolte = dateRecolte;
        this.quantiteKg = quantiteKg;
        this.qualite = qualite;
        this.statut = statut;
        this.observation = observation;
        this.motifAnnulation = motifAnnulation;
        this.utilisateurCreateur = utilisateurCreateur;
    }

    // ---------- Getters ----------

    public Long getIdRecolte() {
        return idRecolte;
    }

    public Parcelle getParcelle() {
        return parcelle;
    }

    public String getReference() {
        return reference;
    }

    public LocalDate getDateRecolte() {
        return dateRecolte;
    }

    public BigDecimal getQuantiteKg() {
        return quantiteKg;
    }

    public String getQualite() {
        return qualite;
    }

    public String getStatut() {
        return statut;
    }

    public String getObservation() {
        return observation;
    }

    public String getMotifAnnulation() {
        return motifAnnulation;
    }

    public Long getAnnulePar() {
        return annulePar;
    }

    public OffsetDateTime getDateAnnulation() {
        return dateAnnulation;
    }

    public Utilisateur getUtilisateurCreateur() {
        return utilisateurCreateur;
    }

    // ---------- Setters ----------

    public void setIdRecolte(Long idRecolte) {
        this.idRecolte = idRecolte;
    }

    public void setParcelle(Parcelle parcelle) {
        this.parcelle = parcelle;
    }

    public void setReference(String reference) {
        this.reference = reference;
    }

    public void setDateRecolte(LocalDate dateRecolte) {
        this.dateRecolte = dateRecolte;
    }

    public void setQuantiteKg(BigDecimal quantiteKg) {
        this.quantiteKg = quantiteKg;
    }

    public void setQualite(String qualite) {
        this.qualite = qualite;
    }

    public void setStatut(String statut) {
        this.statut = statut;
    }

    public void setObservation(String observation) {
        this.observation = observation;
    }

    public void setMotifAnnulation(String motifAnnulation) {
        this.motifAnnulation = motifAnnulation;
    }

    public void setAnnulePar(Long annulePar) {
        this.annulePar = annulePar;
    }

    public void setDateAnnulation(OffsetDateTime dateAnnulation) {
        this.dateAnnulation = dateAnnulation;
    }

    public void setUtilisateurCreateur(Utilisateur utilisateurCreateur) {
        this.utilisateurCreateur = utilisateurCreateur;
    }
}
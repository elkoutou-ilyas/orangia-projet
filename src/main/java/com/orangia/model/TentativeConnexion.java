package com.orangia.model;

import java.time.OffsetDateTime;

/**
 * Représente une tentative de connexion enregistrée dans {@code TENTATIVE_CONNEXION}.
 * Aucun mot de passe ni code secret ne doit jamais être stocké dans cette entité.
 */
public class TentativeConnexion {

    private Long idTentative;
    private String identifiant;
    private String adresseIp;
    private String userAgent;
    private boolean succes;
    private String motifEchec;
    private OffsetDateTime dateTentative;

    public TentativeConnexion() {
    }

    public TentativeConnexion(Long idTentative, String identifiant, String adresseIp,
                              String userAgent, boolean succes, String motifEchec,
                              OffsetDateTime dateTentative) {
        this.idTentative = idTentative;
        this.identifiant = identifiant;
        this.adresseIp = adresseIp;
        this.userAgent = userAgent;
        this.succes = succes;
        this.motifEchec = motifEchec;
        this.dateTentative = dateTentative;
    }

    public Long getIdTentative() {
        return idTentative;
    }

    public void setIdTentative(Long idTentative) {
        this.idTentative = idTentative;
    }

    public String getIdentifiant() {
        return identifiant;
    }

    public void setIdentifiant(String identifiant) {
        this.identifiant = identifiant;
    }

    public String getAdresseIp() {
        return adresseIp;
    }

    public void setAdresseIp(String adresseIp) {
        this.adresseIp = adresseIp;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    public boolean isSucces() {
        return succes;
    }

    public void setSucces(boolean succes) {
        this.succes = succes;
    }

    public String getMotifEchec() {
        return motifEchec;
    }

    public void setMotifEchec(String motifEchec) {
        this.motifEchec = motifEchec;
    }

    public OffsetDateTime getDateTentative() {
        return dateTentative;
    }

    public void setDateTentative(OffsetDateTime dateTentative) {
        this.dateTentative = dateTentative;
    }
}

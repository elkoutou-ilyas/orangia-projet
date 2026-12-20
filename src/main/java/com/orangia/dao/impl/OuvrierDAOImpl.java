package com.orangia.dao.impl;

import com.orangia.dao.interfaces.OuvrierDAO;
import com.orangia.database.DatabaseConfig;
import com.orangia.model.Ouvrier;

import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class OuvrierDAOImpl implements OuvrierDAO {

    private Connection openConnection() throws SQLException {
        return DriverManager.getConnection(
                DatabaseConfig.getUrl(),
                DatabaseConfig.getUser(),
                DatabaseConfig.getPassword()
        );
    }

    @Override
    public Ouvrier save(Ouvrier ouvrier) {
        String sql = """
                INSERT INTO ouvrier (code_ouvrier, nom, prenom, cin, date_naissance, poste, type_contrat,
                                     telephone, adresse, date_embauche, categorie_ouvrier, statut,
                                     type_remuneration, salaire_mensuel_fixe, taux_journalier,
                                     mode_paiement_defaut, rib_bancaire)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setString(1, ouvrier.getCodeOuvrier());
            ps.setString(2, ouvrier.getNom());
            ps.setString(3, ouvrier.getPrenom());
            ps.setString(4, ouvrier.getCin());
            setNullableDate(ps, 5, ouvrier.getDateNaissance());
            ps.setString(6, ouvrier.getPoste());
            ps.setString(7, ouvrier.getTypeContrat() != null ? ouvrier.getTypeContrat() : "PERMANENT");
            ps.setString(8, ouvrier.getTelephone());
            ps.setString(9, ouvrier.getAdresse());
            setNullableDate(ps, 10, ouvrier.getDateEmbauche());
            ps.setString(11, ouvrier.getCategorieOuvrier());
            ps.setString(12, ouvrier.getStatut() != null ? ouvrier.getStatut() : "ACTIF");
            ps.setString(13, ouvrier.getTypeRemuneration() != null ? ouvrier.getTypeRemuneration() : "JOURNALIER");
            setNullableDecimal(ps, 14, ouvrier.getSalaireMensuelFixe());
            setNullableDecimal(ps, 15, ouvrier.getTauxJournalier());
            ps.setString(16, ouvrier.getModePaiementDefaut() != null ? ouvrier.getModePaiementDefaut() : "ESPECE");
            ps.setString(17, ouvrier.getRibBancaire());

            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    ouvrier.setIdOuvrier(rs.getLong(1));
                }
            }
            return ouvrier;
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lors de l'enregistrement de l'ouvrier", e);
        }
    }

    @Override
    public void update(Ouvrier ouvrier) {
        String sql = """
                UPDATE ouvrier
                SET code_ouvrier = ?, nom = ?, prenom = ?, cin = ?, date_naissance = ?,
                    poste = ?, type_contrat = ?, telephone = ?, adresse = ?,
                    date_embauche = ?, categorie_ouvrier = ?, statut = ?,
                    type_remuneration = ?, salaire_mensuel_fixe = ?, taux_journalier = ?,
                    mode_paiement_defaut = ?, rib_bancaire = ?
                WHERE id_ouvrier = ?
                """;
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, ouvrier.getCodeOuvrier());
            ps.setString(2, ouvrier.getNom());
            ps.setString(3, ouvrier.getPrenom());
            ps.setString(4, ouvrier.getCin());
            setNullableDate(ps, 5, ouvrier.getDateNaissance());
            ps.setString(6, ouvrier.getPoste());
            ps.setString(7, ouvrier.getTypeContrat() != null ? ouvrier.getTypeContrat() : "PERMANENT");
            ps.setString(8, ouvrier.getTelephone());
            ps.setString(9, ouvrier.getAdresse());
            setNullableDate(ps, 10, ouvrier.getDateEmbauche());
            ps.setString(11, ouvrier.getCategorieOuvrier());
            ps.setString(12, ouvrier.getStatut());
            ps.setString(13, ouvrier.getTypeRemuneration() != null ? ouvrier.getTypeRemuneration() : "JOURNALIER");
            setNullableDecimal(ps, 14, ouvrier.getSalaireMensuelFixe());
            setNullableDecimal(ps, 15, ouvrier.getTauxJournalier());
            ps.setString(16, ouvrier.getModePaiementDefaut() != null ? ouvrier.getModePaiementDefaut() : "ESPECE");
            ps.setString(17, ouvrier.getRibBancaire());
            ps.setLong(18, ouvrier.getIdOuvrier());

            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lors de la mise à jour de l'ouvrier id=" + ouvrier.getIdOuvrier(), e);
        }
    }

    @Override
    public Optional<Ouvrier> findById(Long idOuvrier) {
        String sql = "SELECT * FROM ouvrier WHERE id_ouvrier = ?";
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setLong(1, idOuvrier);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
            }
            return Optional.empty();
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lors de la recherche de l'ouvrier id=" + idOuvrier, e);
        }
    }

    @Override
    public Optional<Ouvrier> findByCode(String codeOuvrier) {
        String sql = "SELECT * FROM ouvrier WHERE code_ouvrier = ?";
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, codeOuvrier);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
            }
            return Optional.empty();
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lors de la recherche de l'ouvrier code=" + codeOuvrier, e);
        }
    }

    @Override
    public List<Ouvrier> findByFermeId(Long idFerme) {
        String sql = """
                SELECT DISTINCT o.*
                FROM ouvrier o
                INNER JOIN affectation_ouvrier a ON o.id_ouvrier = a.id_ouvrier
                WHERE a.id_ferme = ?
                ORDER BY o.nom ASC, o.prenom ASC, o.code_ouvrier ASC
                """;
        List<Ouvrier> list = new ArrayList<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setLong(1, idFerme);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
            return list;
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lors de la recherche des ouvriers pour la ferme id=" + idFerme, e);
        }
    }

    @Override
    public List<Ouvrier> findAll() {
        String sql = "SELECT * FROM ouvrier ORDER BY id_ouvrier";
        List<Ouvrier> list = new ArrayList<>();
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lors de la récupération de tous les ouvriers", e);
        }
    }

    @Override
    public void updateStatut(Long idOuvrier, String statut) {
        String sql = "UPDATE ouvrier SET statut = ? WHERE id_ouvrier = ?";
        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, statut);
            ps.setLong(2, idOuvrier);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lors de la mise à jour du statut de l'ouvrier id=" + idOuvrier, e);
        }
    }

    private Ouvrier mapRow(ResultSet rs) throws SQLException {
        Ouvrier o = new Ouvrier();
        o.setIdOuvrier(rs.getLong("id_ouvrier"));
        o.setCodeOuvrier(rs.getString("code_ouvrier"));
        o.setNom(rs.getString("nom"));
        o.setPrenom(rs.getString("prenom"));
        o.setCin(rs.getString("cin"));
        o.setDateNaissance(getNullableDate(rs, "date_naissance"));
        o.setPoste(rs.getString("poste"));
        o.setTypeContrat(rs.getString("type_contrat"));
        o.setTelephone(rs.getString("telephone"));
        o.setAdresse(rs.getString("adresse"));
        o.setDateEmbauche(getNullableDate(rs, "date_embauche"));
        o.setCategorieOuvrier(rs.getString("categorie_ouvrier"));
        o.setStatut(rs.getString("statut"));
        o.setTypeRemuneration(getOptionalString(rs, "type_remuneration", "JOURNALIER"));
        o.setSalaireMensuelFixe(getOptionalDecimal(rs, "salaire_mensuel_fixe"));
        o.setTauxJournalier(getOptionalDecimal(rs, "taux_journalier"));
        o.setModePaiementDefaut(getOptionalString(rs, "mode_paiement_defaut", "ESPECE"));
        o.setRibBancaire(getOptionalString(rs, "rib_bancaire", null));
        return o;
    }

    private static void setNullableDecimal(PreparedStatement ps, int index, java.math.BigDecimal value)
            throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.NUMERIC);
        } else {
            ps.setBigDecimal(index, value);
        }
    }

    private static String getOptionalString(ResultSet rs, String column, String fallback) {
        try {
            String value = rs.getString(column);
            return value == null ? fallback : value;
        } catch (SQLException ignored) {
            return fallback;
        }
    }

    private static java.math.BigDecimal getOptionalDecimal(ResultSet rs, String column) {
        try {
            return rs.getBigDecimal(column);
        } catch (SQLException ignored) {
            return null;
        }
    }

    private static void setNullableDate(PreparedStatement ps, int index, LocalDate value)
            throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.DATE);
        } else {
            ps.setDate(index, Date.valueOf(value));
        }
    }

    private static LocalDate getNullableDate(ResultSet rs, String column) throws SQLException {
        Date value = rs.getDate(column);
        return value == null ? null : value.toLocalDate();
    }
}
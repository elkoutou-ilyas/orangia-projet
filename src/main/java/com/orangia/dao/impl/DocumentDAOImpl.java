package com.orangia.dao.impl;

import com.orangia.dao.interfaces.DocumentDAO;
import com.orangia.database.BaseDAO;
import com.orangia.exception.DatabaseException;
import com.orangia.model.Document;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Implementation JDBC de {@link DocumentDAO} (table DOCUMENT).
 *
 * <p>La table DOCUMENT ne contient ni colonne {@code type_document} ni colonne
 * {@code date_creation} dans le schema de reference. Seules les colonnes
 * reelles sont donc lues et ecrites. Le type metier disponible etant
 * {@code type_operation}, {@link #findByType(String)} filtre sur cette
 * colonne.</p>
 *
 * <p>Ne gere que les metadonnees (nom, chemin, type, entite associee).
 * Aucune suppression physique n'est exposee : les documents associes aux
 * operations metier sont conserves.</p>
 */
public class DocumentDAOImpl extends BaseDAO implements DocumentDAO {

    private static final String COLS =
            "id_document, nom_fichier, chemin_fichier, extension, "
          + "type_mime, taille_octets, type_operation, id_operation, ajoute_par";

    private static final String SELECT_BASE = "SELECT " + COLS + " FROM DOCUMENT ";
    private static final String ORDER = " ORDER BY id_document DESC";

    @Override
    public Optional<Document> findById(Long idDocument) {
        List<Document> list = query(SELECT_BASE + "WHERE id_document = ?", idDocument);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    @Override
    public List<Document> findAll() {
        return query(SELECT_BASE + ORDER);
    }

    /**
     * La table ne portant pas de colonne {@code type_document}, le type
     * recherche est applique a la colonne reelle {@code type_operation}.
     */
    @Override
    public List<Document> findByType(String typeDocument) {
        return query(SELECT_BASE + "WHERE type_operation = ?" + ORDER, typeDocument);
    }

    @Override
    public List<Document> findByEntite(String typeOperation, Long idOperation) {
        return query(SELECT_BASE + "WHERE type_operation = ? AND id_operation = ?" + ORDER,
                typeOperation, idOperation);
    }

    @Override
    public Document save(Document d) {
        if (d == null || d.getNomFichier() == null || d.getCheminFichier() == null) {
            throw new DatabaseException("Document invalide : nom et chemin du fichier obligatoires");
        }
        String sql = "INSERT INTO DOCUMENT (nom_fichier, chemin_fichier, extension, "
                   + "type_mime, taille_octets, type_operation, id_operation, ajoute_par) "
                   + "VALUES (?, ?, ?, ?, ?, ?, ?, ?) "
                   + "RETURNING id_document";
        try (Connection cn = getConnection();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            int i = 1;
            ps.setString(i++, d.getNomFichier());
            ps.setString(i++, d.getCheminFichier());
            ps.setString(i++, d.getExtension());
            ps.setString(i++, d.getTypeMime());
            setLong(ps, i++, d.getTailleOctets());
            ps.setString(i++, d.getTypeOperation());
            setLong(ps, i++, d.getIdOperation());
            setLong(ps, i, d.getAjoutePar());

            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                d.setIdDocument(rs.getLong("id_document"));
            }
            return d;
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de l'enregistrement du document", e);
        }
    }

    @Override
    public void update(Document d) {
        if (d == null || d.getIdDocument() == null) {
            throw new DatabaseException("Document invalide : identifiant obligatoire");
        }
        // L'auteur (ajoute_par) n'est jamais modifie.
        String sql = "UPDATE DOCUMENT SET nom_fichier = ?, chemin_fichier = ?, "
                   + "extension = ?, type_mime = ?, taille_octets = ?, type_operation = ?, "
                   + "id_operation = ? WHERE id_document = ?";
        try (Connection cn = getConnection();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            int i = 1;
            ps.setString(i++, d.getNomFichier());
            ps.setString(i++, d.getCheminFichier());
            ps.setString(i++, d.getExtension());
            ps.setString(i++, d.getTypeMime());
            setLong(ps, i++, d.getTailleOctets());
            ps.setString(i++, d.getTypeOperation());
            setLong(ps, i++, d.getIdOperation());
            ps.setLong(i, d.getIdDocument());
            if (ps.executeUpdate() == 0) {
                throw new DatabaseException("Document introuvable : " + d.getIdDocument());
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la modification du document", e);
        }
    }

    // ---------- helpers ----------

    private static void setLong(PreparedStatement ps, int index, Long value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.BIGINT);
        } else {
            ps.setLong(index, value);
        }
    }

    private static Long getLong(ResultSet rs, String column) throws SQLException {
        long v = rs.getLong(column);
        return rs.wasNull() ? null : v;
    }

    private List<Document> query(String sql, Object... params) {
        List<Document> result = new ArrayList<>();
        try (Connection cn = getConnection();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lors de la lecture des documents", e);
        }
        return result;
    }

    private Document map(ResultSet rs) throws SQLException {
        // type_document et date_creation n'existent pas dans la table reelle :
        // les proprietes correspondantes du modele restent non renseignees.
        return new Document(
                rs.getLong("id_document"),
                null,
                rs.getString("nom_fichier"),
                rs.getString("chemin_fichier"),
                rs.getString("extension"),
                rs.getString("type_mime"),
                getLong(rs, "taille_octets"),
                rs.getString("type_operation"),
                getLong(rs, "id_operation"),
                getLong(rs, "ajoute_par"),
                null);
    }
}

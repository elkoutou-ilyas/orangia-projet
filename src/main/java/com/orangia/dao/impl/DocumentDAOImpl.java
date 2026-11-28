package com.orangia.dao.impl;

import com.orangia.dao.interfaces.DocumentDAO;
import com.orangia.database.BaseDAO;
import com.orangia.model.Document;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Implémentation JDBC de DocumentDAO.
 *
 * typeDocument et dateCreation sont présents dans le Model mais absents de DOCUMENT :
 * ils ne sont pas persistés (migration externe requise).
 */
public class DocumentDAOImpl extends BaseDAO implements DocumentDAO {

    private Document map(ResultSet rs) throws SQLException {
        Document d = new Document();
        d.setIdDocument(rs.getLong("id_document"));
        d.setNomFichier(rs.getString("nom_fichier"));
        d.setCheminFichier(rs.getString("chemin_fichier"));
        d.setExtension(rs.getString("extension"));
        d.setTypeMime(rs.getString("type_mime"));
        d.setTailleOctets((Long) rs.getObject("taille_octets"));
        d.setTypeOperation(rs.getString("type_operation"));
        d.setIdOperation((Long) rs.getObject("id_operation"));
        d.setAjoutePar((Long) rs.getObject("ajoute_par"));
        // typeDocument et dateCreation non persistes : colonnes absentes
        return d;
    }

    @Override
    public Optional<Document> findById(Long idDocument) {
        if (idDocument == null) {
            return Optional.empty();
        }
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM DOCUMENT WHERE id_document = ?")) {
            ps.setLong(1, idDocument);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture document", e);
        }
    }

    @Override
    public List<Document> findAll() {
        List<Document> list = new ArrayList<>();
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM DOCUMENT ORDER BY id_document DESC");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture documents", e);
        }
        return list;
    }

    @Override
    public List<Document> findByType(String typeDocument) {
        // typeDocument non persiste : recherche sur type_operation
        List<Document> list = new ArrayList<>();
        if (typeDocument == null || typeDocument.isBlank()) {
            return list;
        }
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "SELECT * FROM DOCUMENT WHERE type_operation = ? ORDER BY id_document DESC")) {
            ps.setString(1, typeDocument);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture documents par type", e);
        }
        return list;
    }

    @Override
    public List<Document> findByEntite(String typeOperation, Long idOperation) {
        List<Document> list = new ArrayList<>();
        if (typeOperation == null || typeOperation.isBlank()) {
            return list;
        }
        StringBuilder sql = new StringBuilder("SELECT * FROM DOCUMENT WHERE type_operation = ?");
        if (idOperation != null) {
            sql.append(" AND id_operation = ?");
        }
        sql.append(" ORDER BY id_document DESC");
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(sql.toString())) {
            ps.setString(1, typeOperation);
            if (idOperation != null) {
                ps.setLong(2, idOperation);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture documents par entite", e);
        }
        return list;
    }

    @Override
    public Document save(Document document) {
        String sql = "INSERT INTO DOCUMENT (nom_fichier, chemin_fichier, extension, type_mime, taille_octets, type_operation, id_operation, ajoute_par) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, document.getNomFichier());
            ps.setString(2, document.getCheminFichier());
            ps.setString(3, document.getExtension());
            ps.setString(4, document.getTypeMime());
            if (document.getTailleOctets() != null) {
                ps.setLong(5, document.getTailleOctets());
            } else {
                ps.setNull(5, Types.BIGINT);
            }
            ps.setString(6, document.getTypeOperation());
            if (document.getIdOperation() != null) {
                ps.setLong(7, document.getIdOperation());
            } else {
                ps.setNull(7, Types.BIGINT);
            }
            if (document.getAjoutePar() != null) {
                ps.setLong(8, document.getAjoutePar());
            } else {
                ps.setNull(8, Types.BIGINT);
            }
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    document.setIdDocument(keys.getLong(1));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur creation document", e);
        }
        return document;
    }

    @Override
    public void update(Document document) {
        String sql = "UPDATE DOCUMENT SET nom_fichier = ?, chemin_fichier = ?, extension = ?, type_mime = ?, "
                + "taille_octets = ?, type_operation = ?, id_operation = ?, ajoute_par = ? WHERE id_document = ?";
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, document.getNomFichier());
            ps.setString(2, document.getCheminFichier());
            ps.setString(3, document.getExtension());
            ps.setString(4, document.getTypeMime());
            if (document.getTailleOctets() != null) {
                ps.setLong(5, document.getTailleOctets());
            } else {
                ps.setNull(5, Types.BIGINT);
            }
            ps.setString(6, document.getTypeOperation());
            if (document.getIdOperation() != null) {
                ps.setLong(7, document.getIdOperation());
            } else {
                ps.setNull(7, Types.BIGINT);
            }
            if (document.getAjoutePar() != null) {
                ps.setLong(8, document.getAjoutePar());
            } else {
                ps.setNull(8, Types.BIGINT);
            }
            ps.setLong(9, document.getIdDocument());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Erreur modification document", e);
        }
    }
}

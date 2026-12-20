package com.orangia.dao.impl;

import com.orangia.dao.interfaces.NotificationDAO;
import com.orangia.database.BaseDAO;
import com.orangia.exception.DatabaseException;
import com.orangia.model.Notification;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class NotificationDAOImpl extends BaseDAO implements NotificationDAO {

    private static volatile boolean schemaChecked = false;
    private static volatile boolean hasExpediteurColumn = false;

    private static final String SELECT_WITH_USERS = """
            SELECT n.*,
                   TRIM(COALESCE(exp.prenom, '') || ' ' || COALESCE(exp.nom, '')) AS exp_nom,
                   exp_r.nom_role AS exp_role,
                   TRIM(COALESCE(dest.prenom, '') || ' ' || COALESCE(dest.nom, '')) AS dest_nom,
                   dest_r.nom_role AS dest_role
            FROM NOTIFICATION n
            LEFT JOIN UTILISATEUR exp ON exp.id_utilisateur = n.id_expediteur
            LEFT JOIN ROLE exp_r ON exp_r.id_role = exp.id_role
            LEFT JOIN UTILISATEUR dest ON dest.id_utilisateur = n.id_utilisateur
            LEFT JOIN ROLE dest_r ON dest_r.id_role = dest.id_role
            """;

    private static final String SELECT_BASIC = "SELECT n.* FROM NOTIFICATION n ";

    private void ensureSchema(Connection c) {
        if (schemaChecked) return;
        synchronized (NotificationDAOImpl.class) {
            if (schemaChecked) return;
            try (Statement st = c.createStatement()) {
                st.execute("ALTER TABLE NOTIFICATION ADD COLUMN IF NOT EXISTS id_expediteur BIGINT REFERENCES UTILISATEUR(id_utilisateur)");
                st.execute("CREATE INDEX IF NOT EXISTS idx_notification_expediteur ON NOTIFICATION(id_expediteur)");
                hasExpediteurColumn = true;
            } catch (SQLException e) {
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT 1 FROM information_schema.columns " +
                                "WHERE LOWER(table_name) = 'notification' AND LOWER(column_name) = 'id_expediteur'");
                     ResultSet rs = ps.executeQuery()) {
                    hasExpediteurColumn = rs.next();
                } catch (SQLException ignored) {
                    hasExpediteurColumn = false;
                }
            } finally {
                schemaChecked = true;
            }
        }
    }

    private String baseSelect(Connection c) {
        ensureSchema(c);
        return hasExpediteurColumn ? SELECT_WITH_USERS : SELECT_BASIC;
    }

    private Notification map(ResultSet rs) throws SQLException {
        Notification n = new Notification();
        n.setIdNotification(rs.getLong("id_notification"));
        n.setIdUtilisateur(rs.getLong("id_utilisateur"));
        if (hasExpediteurColumn) {
            long expId = rs.getLong("id_expediteur");
            n.setIdExpediteur(rs.wasNull() ? null : expId);
            n.setNomExpediteur(trimToNull(rs, "exp_nom"));
            n.setRoleExpediteur(trimToNull(rs, "exp_role"));
            n.setNomDestinataire(trimToNull(rs, "dest_nom"));
            n.setRoleDestinataire(trimToNull(rs, "dest_role"));
        }
        n.setTitre(rs.getString("titre"));
        n.setMessage(rs.getString("message"));
        n.setTypeNotification(rs.getString("type_notification"));
        n.setLu(rs.getBoolean("lu"));
        n.setDateCreation(rs.getObject("date_creation", OffsetDateTime.class));
        return n;
    }

    private static String trimToNull(ResultSet rs, String col) {
        try {
            String v = rs.getString(col);
            if (v == null) return null;
            String trimmed = v.trim();
            return trimmed.isEmpty() ? null : trimmed;
        } catch (SQLException ignored) {
            return null;
        }
    }

    @Override
    public Optional<Notification> findById(Long idNotification) {
        try (Connection c = getConnection()) {
            String sql = baseSelect(c) + "WHERE n.id_notification = ?";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setLong(1, idNotification);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.empty();
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture notification", e);
        }
    }

    @Override
    public List<Notification> findAll() {
        List<Notification> list = new ArrayList<>();
        try (Connection c = getConnection()) {
            String sql = baseSelect(c) + "ORDER BY n.date_creation DESC";
            try (PreparedStatement ps = c.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture notifications", e);
        }
        return list;
    }

    @Override
    public List<Notification> findByDestinataireId(Long idDestinataire) {
        List<Notification> list = new ArrayList<>();
        try (Connection c = getConnection()) {
            String sql = baseSelect(c) + "WHERE n.id_utilisateur = ? ORDER BY n.date_creation DESC";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setLong(1, idDestinataire);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(map(rs));
                    }
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture notifications du destinataire", e);
        }
        return list;
    }

    @Override
    public List<Notification> findUnreadByDestinataireId(Long idDestinataire) {
        List<Notification> list = new ArrayList<>();
        try (Connection c = getConnection()) {
            String sql = baseSelect(c) + "WHERE n.id_utilisateur = ? AND n.lu = FALSE ORDER BY n.date_creation DESC";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setLong(1, idDestinataire);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(map(rs));
                    }
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture notifications non lues", e);
        }
        return list;
    }

    @Override
    public List<Notification> findByExpediteurId(Long idExpediteur) {
        if (idExpediteur == null) return List.of();
        List<Notification> list = new ArrayList<>();
        try (Connection c = getConnection()) {
            ensureSchema(c);
            if (!hasExpediteurColumn) return list;
            String sql = baseSelect(c) + "WHERE n.id_expediteur = ? ORDER BY n.date_creation DESC";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setLong(1, idExpediteur);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(map(rs));
                    }
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture notifications envoyées", e);
        }
        return list;
    }

    @Override
    public Notification save(Notification notification) {
        try (Connection c = getConnection()) {
            ensureSchema(c);
            String sql = hasExpediteurColumn
                    ? "INSERT INTO NOTIFICATION (id_utilisateur, titre, message, type_notification, lu, id_expediteur) "
                      + "VALUES (?, ?, ?, ?, ?, ?) RETURNING id_notification, date_creation"
                    : "INSERT INTO NOTIFICATION (id_utilisateur, titre, message, type_notification, lu) "
                      + "VALUES (?, ?, ?, ?, ?) RETURNING id_notification, date_creation";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                fill(ps, notification);
                if (hasExpediteurColumn) {
                    if (notification.getIdExpediteur() != null) {
                        ps.setLong(6, notification.getIdExpediteur());
                    } else {
                        ps.setNull(6, Types.BIGINT);
                    }
                }
                try (ResultSet keys = ps.executeQuery()) {
                    if (keys.next()) {
                        notification.setIdNotification(keys.getLong("id_notification"));
                        notification.setDateCreation(
                                keys.getObject("date_creation", OffsetDateTime.class));
                    }
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur creation notification", e);
        }
        return notification;
    }

    @Override
    public void update(Notification notification) {
        try (Connection c = getConnection()) {
            ensureSchema(c);
            String sql = hasExpediteurColumn
                    ? "UPDATE NOTIFICATION SET id_utilisateur = ?, titre = ?, message = ?, "
                      + "type_notification = ?, lu = ?, id_expediteur = ? WHERE id_notification = ?"
                    : "UPDATE NOTIFICATION SET id_utilisateur = ?, titre = ?, message = ?, "
                      + "type_notification = ?, lu = ? WHERE id_notification = ?";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                fill(ps, notification);
                if (hasExpediteurColumn) {
                    if (notification.getIdExpediteur() != null) {
                        ps.setLong(6, notification.getIdExpediteur());
                    } else {
                        ps.setNull(6, Types.BIGINT);
                    }
                    ps.setLong(7, notification.getIdNotification());
                } else {
                    ps.setLong(6, notification.getIdNotification());
                }
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur modification notification", e);
        }
    }

    @Override
    public void markAsRead(Long idNotification) {
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "UPDATE NOTIFICATION SET lu = TRUE WHERE id_notification = ?")) {
            ps.setLong(1, idNotification);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Erreur marquage notification lue", e);
        }
    }

    @Override
    public void markAllAsRead(Long idUtilisateur) {
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE NOTIFICATION SET lu = TRUE WHERE id_utilisateur = ? AND lu = FALSE")) {
            ps.setLong(1, idUtilisateur);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Erreur marquage toutes notifications lues", e);
        }
    }

    private void fill(PreparedStatement ps, Notification n) throws SQLException {
        ps.setLong(1, n.getIdUtilisateur());
        ps.setString(2, n.getTitre());
        ps.setString(3, n.getMessage());
        ps.setString(4, n.getTypeNotification());
        ps.setBoolean(5, n.isLu());
    }
}

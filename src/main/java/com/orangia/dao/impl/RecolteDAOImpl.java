package com.orangia.dao.impl;

import com.orangia.dao.interfaces.RecolteDAO;
import com.orangia.database.BaseDAO;
import com.orangia.model.Recolte;
import com.orangia.model.Parcelle;
import com.orangia.model.Utilisateur;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Implémentation JDBC de RecolteDAO.
 *
 * motifAnnulation est présent dans le Model mais absent de RECOLTE : il n'est pas persisté
 * (migration externe requise). Le champ cree_par est mappé vers Utilisateur (id uniquement).
 */
public class RecolteDAOImpl extends BaseDAO implements RecolteDAO {

    private Recolte map(ResultSet rs) throws SQLException {
        Recolte r = new Recolte();
        r.setIdRecolte(rs.getLong("id_recolte"));
        Parcelle p = new Parcelle();
        p.setIdParcelle(rs.getLong("id_parcelle"));
        r.setParcelle(p);
        r.setReference(rs.getString("reference"));
        Date d = rs.getDate("date_recolte");
        if (d != null) {
            r.setDateRecolte(d.toLocalDate());
        }
        r.setQuantiteKg(rs.getBigDecimal("quantite_kg"));
        r.setQualite(rs.getString("qualite"));
        r.setStatut(rs.getString("statut"));
        r.setObservation(rs.getString("observation"));
        // motifAnnulation non persisté : colonne absente
        long creePar = rs.getLong("cree_par");
        if (!rs.wasNull()) {
            Utilisateur u = new Utilisateur();
            u.setIdUtilisateur(creePar);
            r.setUtilisateurCreateur(u);
        }
        return r;
    }

    @Override
    public Optional<Recolte> findById(Long idRecolte) {
        if (idRecolte == null) {
            return Optional.empty();
        }
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM RECOLTE WHERE id_recolte = ?")) {
            ps.setLong(1, idRecolte);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture recolte", e);
        }
    }

    @Override
    public List<Recolte> findAll() {
        List<Recolte> list = new ArrayList<>();
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM RECOLTE ORDER BY date_recolte DESC, id_recolte DESC");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture recoltes", e);
        }
        return list;
    }

    @Override
    public List<Recolte> findByFermeId(Long idFerme) {
        List<Recolte> list = new ArrayList<>();
        if (idFerme == null) {
            return list;
        }
        String sql = "SELECT r.* FROM RECOLTE r JOIN PARCELLE p ON p.id_parcelle = r.id_parcelle WHERE p.id_ferme = ? ORDER BY r.date_recolte DESC";
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, idFerme);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture recoltes par ferme", e);
        }
        return list;
    }

    @Override
    public List<Recolte> findByParcelleId(Long idParcelle) {
        List<Recolte> list = new ArrayList<>();
        if (idParcelle == null) {
            return list;
        }
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT * FROM RECOLTE WHERE id_parcelle = ? ORDER BY date_recolte DESC")) {
            ps.setLong(1, idParcelle);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture recoltes par parcelle", e);
        }
        return list;
    }

    @Override
    public List<Recolte> findByPeriod(LocalDate dateDebut, LocalDate dateFin) {
        List<Recolte> list = new ArrayList<>();
        if (dateDebut == null || dateFin == null) {
            return list;
        }
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "SELECT * FROM RECOLTE WHERE date_recolte BETWEEN ? AND ? ORDER BY date_recolte ASC")) {
            ps.setDate(1, Date.valueOf(dateDebut));
            ps.setDate(2, Date.valueOf(dateFin));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur lecture recoltes par periode", e);
        }
        return list;
    }

    @Override
    public Recolte save(Recolte recolte) {
        String sql = "INSERT INTO RECOLTE (id_parcelle, reference, date_recolte, quantite_kg, qualite, statut, observation, cree_par) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, recolte.getParcelle() != null ? recolte.getParcelle().getIdParcelle() : null);
            ps.setString(2, recolte.getReference());
            ps.setDate(3, recolte.getDateRecolte() != null ? Date.valueOf(recolte.getDateRecolte()) : null);
            ps.setBigDecimal(4, recolte.getQuantiteKg());
            ps.setString(5, recolte.getQualite());
            ps.setString(6, recolte.getStatut() == null ? "ENREGISTREE" : recolte.getStatut());
            ps.setString(7, recolte.getObservation());
            if (recolte.getUtilisateurCreateur() != null) {
                ps.setLong(8, recolte.getUtilisateurCreateur().getIdUtilisateur());
            } else {
                ps.setNull(8, Types.BIGINT);
            }
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    recolte.setIdRecolte(keys.getLong(1));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Erreur creation recolte", e);
        }
        return recolte;
    }

    @Override
    public void update(Recolte recolte) {
        String sql = "UPDATE RECOLTE SET id_parcelle = ?, reference = ?, date_recolte = ?, quantite_kg = ?, "
                + "qualite = ?, statut = ?, observation = ? WHERE id_recolte = ?";
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, recolte.getParcelle() != null ? recolte.getParcelle().getIdParcelle() : null);
            ps.setString(2, recolte.getReference());
            ps.setDate(3, recolte.getDateRecolte() != null ? Date.valueOf(recolte.getDateRecolte()) : null);
            ps.setBigDecimal(4, recolte.getQuantiteKg());
            ps.setString(5, recolte.getQualite());
            ps.setString(6, recolte.getStatut());
            ps.setString(7, recolte.getObservation());
            ps.setLong(8, recolte.getIdRecolte());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Erreur modification recolte", e);
        }
    }

    @Override
    public void cancel(Long idRecolte, String motifAnnulation) {
        // motifAnnulation non persiste : colonne absente de RECOLTE
        try (Connection c = getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "UPDATE RECOLTE SET statut = 'ANNULEE' WHERE id_recolte = ?")) {
            ps.setLong(1, idRecolte);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Erreur annulation recolte", e);
        }
    }
}

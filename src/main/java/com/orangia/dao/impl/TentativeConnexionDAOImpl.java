package com.orangia.dao.impl;

import com.orangia.dao.interfaces.TentativeConnexionDAO;
import com.orangia.database.BaseDAO;
import com.orangia.model.TentativeConnexion;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Implémentation JDBC de {@link TentativeConnexionDAO} sur {@code TENTATIVE_CONNEXION}.
 */
public class TentativeConnexionDAOImpl extends BaseDAO implements TentativeConnexionDAO {

    private static final String INSERT_SQL =
            "INSERT INTO TENTATIVE_CONNEXION " +
            "(identifiant, adresse_ip, user_agent, succes, motif_echec, date_tentative) " +
            "VALUES (?, ?, ?, ?, ?, ?) " +
            "RETURNING id_tentative";

    private static final String FIND_RECENT_SQL =
            "SELECT id_tentative, identifiant, adresse_ip, user_agent, succes, motif_echec, date_tentative " +
            "FROM TENTATIVE_CONNEXION " +
            "WHERE identifiant = ? AND date_tentative >= ? " +
            "ORDER BY date_tentative DESC, id_tentative DESC";

    @Override
    public TentativeConnexion save(TentativeConnexion tentative) throws SQLException {
        try (Connection conn = getConnection()) {
            return save(tentative, conn);
        }
    }

    @Override
    public TentativeConnexion save(TentativeConnexion tentative, Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_SQL)) {

            ps.setString(1, tentative.getIdentifiant());
            setNullableString(ps, 2, tentative.getAdresseIp());
            setNullableString(ps, 3, tentative.getUserAgent());
            ps.setBoolean(4, tentative.isSucces());
            setNullableString(ps, 5, tentative.getMotifEchec());
            OffsetDateTime date = tentative.getDateTentative() != null
                    ? tentative.getDateTentative()
                    : OffsetDateTime.now();
            ps.setObject(6, date);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    tentative.setIdTentative(rs.getLong("id_tentative"));
                    tentative.setDateTentative(date);
                }
            }
        }
        return tentative;
    }

    @Override
    public List<TentativeConnexion> findRecentByIdentifiant(String identifiant, OffsetDateTime depuis)
            throws SQLException {
        List<TentativeConnexion> list = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_RECENT_SQL)) {

            ps.setString(1, identifiant);
            ps.setObject(2, depuis);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    TentativeConnexion t = new TentativeConnexion();
                    t.setIdTentative(rs.getObject("id_tentative", Long.class));
                    t.setIdentifiant(rs.getString("identifiant"));
                    t.setAdresseIp(rs.getString("adresse_ip"));
                    t.setUserAgent(rs.getString("user_agent"));
                    t.setSucces(rs.getBoolean("succes"));
                    t.setMotifEchec(rs.getString("motif_echec"));
                    t.setDateTentative(rs.getObject("date_tentative", OffsetDateTime.class));
                    list.add(t);
                }
            }
        }
        return list;
    }

    @Override
    public void recordDeblocage(String identifiant, OffsetDateTime dateDeblocage) throws SQLException {
        try (Connection conn = getConnection()) {
            recordDeblocage(identifiant, dateDeblocage, conn);
        }
    }

    @Override
    public void recordDeblocage(String identifiant, OffsetDateTime dateDeblocage, Connection conn)
            throws SQLException {
        TentativeConnexion marqueur = new TentativeConnexion(
                null,
                identifiant,
                null,
                "DEBLOCAGE_ADMIN",
                true,
                "DEBLOCAGE_ADMIN",
                dateDeblocage != null ? dateDeblocage : OffsetDateTime.now()
        );
        save(marqueur, conn);
    }

    private static void setNullableString(PreparedStatement ps, int index, String val)
            throws SQLException {
        if (val == null) {
            ps.setNull(index, Types.VARCHAR);
        } else {
            ps.setString(index, val);
        }
    }
}

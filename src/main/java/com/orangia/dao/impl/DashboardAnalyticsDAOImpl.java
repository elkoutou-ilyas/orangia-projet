package com.orangia.dao.impl;

import com.orangia.dao.interfaces.DashboardAnalyticsDAO;
import com.orangia.database.BaseDAO;
import com.orangia.exception.DatabaseException;
import com.orangia.model.DashboardChartData;
import com.orangia.model.RHDashboardDetails;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** PostgreSQL monthly aggregates for the unified role dashboards. */
public class DashboardAnalyticsDAOImpl extends BaseDAO implements DashboardAnalyticsDAO {

    @Override public DashboardChartData findAdminHistory() {
        return read("""
            WITH months AS (
              SELECT generate_series(date_trunc('month',CURRENT_DATE)-interval '11 months',
                                     date_trunc('month',CURRENT_DATE),interval '1 month') AS month_start
            ), revenue AS (
              SELECT date_trunc('month',date_expedition) month_start, sum(montant_total)::numeric total
                FROM EXPEDITION
               WHERE statut='CONFIRMEE' AND is_current=TRUE
                 AND date_expedition >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 1
            ), expenses AS (
              SELECT date_trunc('month',date_depense) month_start, sum(montant)::numeric total
                FROM DEPENSE
               WHERE statut='ENREGISTREE'
                 AND date_depense >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 1
            ), payroll AS (
              SELECT date_trunc('month',periode_debut) month_start, sum(montant_total)::numeric total
                FROM SALAIRE
               WHERE periode_debut >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 1
            ), finance AS (
              SELECT m.month_start, coalesce(r.total,0) revenue,
                     coalesce(e.total,0) expenses, coalesce(p.total,0) payroll
                FROM months m
                LEFT JOIN revenue r USING(month_start)
                LEFT JOIN expenses e USING(month_start)
                LEFT JOIN payroll p USING(month_start)
            ), effective_shipments AS (
              SELECT date_expedition, quantite_kg
                FROM EXPEDITION
               WHERE statut='CONFIRMEE' AND is_current=TRUE
              UNION ALL
              SELECT previous.date_expedition, previous.quantite_kg
                FROM EXPEDITION current_version
                JOIN EXPEDITION previous
                  ON previous.id_expedition=current_version.id_version_precedente
               WHERE current_version.is_current=TRUE
                 AND current_version.statut IN ('REVISION_EN_ATTENTE','ANNULATION_EN_ATTENTE')
                 AND previous.statut='CONFIRMEE'
            ), monthly_harvest AS (
              SELECT date_trunc('month',r.date_recolte) month_start, sum(r.quantite_kg)::numeric total
                FROM RECOLTE r
               WHERE r.statut='ENREGISTREE'
                 AND r.date_recolte < date_trunc('month',CURRENT_DATE)+interval '1 month'
               GROUP BY 1
            ), monthly_shipments AS (
              SELECT date_trunc('month',date_expedition) month_start, sum(quantite_kg)::numeric total
                FROM effective_shipments
               WHERE date_expedition < date_trunc('month',CURRENT_DATE)+interval '1 month'
               GROUP BY 1
            ), stock_opening AS (
              SELECT
                coalesce((SELECT sum(r.quantite_kg) FROM RECOLTE r
                           WHERE r.statut='ENREGISTREE'
                             AND r.date_recolte < date_trunc('month',CURRENT_DATE)-interval '11 months'),0)
                - coalesce((SELECT sum(s.quantite_kg) FROM effective_shipments s
                             WHERE s.date_expedition < date_trunc('month',CURRENT_DATE)-interval '11 months'),0)
                AS quantity
            ), stock_months AS (
              SELECT m.month_start,
                     coalesce(h.total,0) harvested,
                     coalesce(s.total,0) shipped,
                     o.quantity + sum(coalesce(h.total,0)-coalesce(s.total,0))
                       OVER (ORDER BY m.month_start) AS balance
                FROM months m
                LEFT JOIN monthly_harvest h USING(month_start)
                LEFT JOIN monthly_shipments s USING(month_start)
                CROSS JOIN stock_opening o
            )
            SELECT metric_key, series_name, category, metric_value FROM (
              SELECT 'monthly_activity' metric_key, 'Actions enregistrées' series_name,
                     to_char(date_trunc('month',date_action),'YYYY-MM') category, count(*)::numeric metric_value
                FROM JOURNAL_ACTION WHERE date_action >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 3
              UNION ALL
              SELECT 'monthly_users','Comptes créés',to_char(date_trunc('month',date_creation),'YYYY-MM'),count(*)::numeric
                FROM UTILISATEUR WHERE date_creation >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 3
              UNION ALL
              SELECT 'monthly_farms','Fermes créées',to_char(date_trunc('month',date_creation),'YYYY-MM'),count(*)::numeric
                FROM FERME WHERE date_creation >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 3
              UNION ALL
              SELECT 'monthly_active_users','Utilisateurs actifs',to_char(date_trunc('month',date_action),'YYYY-MM'),count(DISTINCT id_utilisateur)::numeric
                FROM JOURNAL_ACTION WHERE id_utilisateur IS NOT NULL
                  AND date_action >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 3
              UNION ALL
              SELECT 'monthly_finance','Chiffre d’affaires confirmé (DH)',to_char(month_start,'YYYY-MM'),revenue
                FROM finance
              UNION ALL
              SELECT 'monthly_finance','Dépenses enregistrées (DH)',to_char(month_start,'YYYY-MM'),expenses
                FROM finance
              UNION ALL
              SELECT 'monthly_finance','Salaires calculés (DH)',to_char(month_start,'YYYY-MM'),payroll
                FROM finance
              UNION ALL
              SELECT 'monthly_finance','Résultat estimé (DH)',to_char(month_start,'YYYY-MM'),
                     revenue-expenses-payroll
                FROM finance
              UNION ALL
              SELECT 'monthly_logistics','Expéditions confirmées (kg)',to_char(month_start,'YYYY-MM'),shipped
                FROM stock_months
              UNION ALL
              SELECT 'monthly_logistics','Stock théorique cumulé (kg)',to_char(month_start,'YYYY-MM'),balance
                FROM stock_months
            ) history ORDER BY category, metric_key, series_name
            """, null);
    }

    @Override public DashboardChartData findResponsableHistory(long fermeId) {
        return read("""
            SELECT metric_key, series_name, category, metric_value FROM (
              SELECT 'monthly_production' metric_key, 'Récoltes (kg)' series_name,
                     to_char(date_trunc('month',r.date_recolte),'YYYY-MM') category, sum(r.quantite_kg)::numeric metric_value
                FROM RECOLTE r JOIN PARCELLE p ON p.id_parcelle=r.id_parcelle
               WHERE p.id_ferme=? AND r.statut='ENREGISTREE'
                 AND r.date_recolte >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 3
              UNION ALL
              SELECT 'monthly_expenses','Dépenses (DH)',to_char(date_trunc('month',date_depense),'YYYY-MM'),sum(montant)::numeric
                FROM DEPENSE WHERE id_ferme=? AND statut='ENREGISTREE'
                  AND date_depense >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 3
              UNION ALL
              SELECT 'monthly_attendance',
                     CASE WHEN statut_presence='ABSENT' THEN 'Absents' ELSE 'Présents' END,
                     to_char(date_trunc('month',pr.date_presence),'YYYY-MM'),count(*)::numeric
                FROM PRESENCE pr JOIN FICHE_PRESENCE f ON f.id_fiche=pr.id_fiche
               WHERE f.id_ferme=? AND pr.statut_presence IN ('PRESENT','RETARD','PARTIEL','ABSENT')
                 AND pr.date_presence >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 2,3
            ) history ORDER BY category, metric_key, series_name
            """, fermeId);
    }

    @Override public DashboardChartData findRhHistory() {
        return read("""
            WITH months AS (
              SELECT generate_series(date_trunc('month',CURRENT_DATE)-interval '11 months',
                                     date_trunc('month',CURRENT_DATE),interval '1 month') AS month_start
            ), hires AS (
              SELECT date_trunc('month',date_embauche) month_start,count(*)::numeric total
                FROM OUVRIER WHERE date_embauche >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 1
            ), attendance AS (
              SELECT date_trunc('month',date_presence) month_start,
                     count(*) FILTER (WHERE statut_presence IN ('PRESENT','RETARD','PARTIEL'))::numeric presents,
                     count(*) FILTER (WHERE statut_presence='ABSENT')::numeric absences
                FROM PRESENCE WHERE statut_presence IN ('PRESENT','RETARD','PARTIEL','ABSENT')
                  AND date_presence >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 1
            )
            SELECT metric_key, series_name, category, metric_value FROM (
              SELECT 'monthly_hires' metric_key, 'Recrutements' series_name,
                     to_char(m.month_start,'YYYY-MM') category, coalesce(h.total,0)::numeric metric_value
                FROM months m LEFT JOIN hires h USING(month_start)
              UNION ALL
              SELECT 'monthly_attendance','Présences',to_char(m.month_start,'YYYY-MM'),coalesce(a.presents,0)::numeric
                FROM months m LEFT JOIN attendance a USING(month_start)
              UNION ALL
              SELECT 'monthly_attendance','Absences',to_char(m.month_start,'YYYY-MM'),coalesce(a.absences,0)::numeric
                FROM months m LEFT JOIN attendance a USING(month_start)
              UNION ALL
              SELECT 'monthly_payroll','Masse salariale (DH)',to_char(date_trunc('month',periode_debut),'YYYY-MM'),sum(montant_total)::numeric
                FROM SALAIRE WHERE periode_debut >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 3
            ) history ORDER BY category, metric_key, series_name
            """, null);
    }

    @Override public RHDashboardDetails findRhDashboardDetails() {
        List<DashboardChartData.Point> farms = readRhDistribution("""
            WITH affectations_actuelles AS (
              SELECT DISTINCT ON (a.id_ouvrier) a.id_ouvrier, a.id_ferme
                FROM AFFECTATION_OUVRIER a
               WHERE a.date_debut <= CURRENT_DATE AND (a.date_fin IS NULL OR a.date_fin >= CURRENT_DATE)
               ORDER BY a.id_ouvrier, a.date_debut DESC, a.id_affectation DESC
            )
            SELECT f.nom_ferme label, count(*)::numeric total
              FROM affectations_actuelles a JOIN OUVRIER o ON o.id_ouvrier=a.id_ouvrier
              JOIN FERME f ON f.id_ferme=a.id_ferme
             WHERE o.statut='ACTIF'
             GROUP BY f.nom_ferme ORDER BY f.nom_ferme
            """);
        List<DashboardChartData.Point> positions = readRhDistribution("""
            SELECT coalesce(nullif(trim(poste),''),'Non renseigné') label, count(*)::numeric total
              FROM OUVRIER WHERE statut='ACTIF'
             GROUP BY 1 ORDER BY total DESC, label
            """);
        return new RHDashboardDetails(farms, positions);
    }

    private List<DashboardChartData.Point> readRhDistribution(String sql) {
        List<DashboardChartData.Point> points = new ArrayList<>();
        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                points.add(new DashboardChartData.Point("", rows.getString("label"), rows.getBigDecimal("total")));
            }
            return points;
        } catch (SQLException e) {
            throw new DatabaseException("Erreur de lecture de la répartition RH.", e);
        }
    }

    @Override public DashboardChartData findComptableHistory() {
        return read("""
            WITH months AS (
              SELECT generate_series(date_trunc('month',CURRENT_DATE)-interval '11 months',
                                     date_trunc('month',CURRENT_DATE),interval '1 month') AS month_start
            ), revenue AS (
              SELECT date_trunc('month',date_expedition) month_start,sum(montant_total)::numeric total
                FROM EXPEDITION WHERE statut='CONFIRMEE' AND is_current=true
                  AND date_expedition >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 1
            ), expenses AS (
              SELECT date_trunc('month',date_depense) month_start,sum(montant)::numeric total
                FROM DEPENSE WHERE statut='ENREGISTREE'
                  AND date_depense >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 1
            ), history AS (
              SELECT 'monthly_finance' metric_key,'Revenus confirmés (DH)' series_name,
                     to_char(month_start,'YYYY-MM') category,total metric_value FROM revenue
              UNION ALL
              SELECT 'monthly_finance','Dépenses (DH)',to_char(month_start,'YYYY-MM'),total FROM expenses
              UNION ALL
              SELECT 'monthly_net_balance','Solde net (DH)',to_char(m.month_start,'YYYY-MM'),
                     coalesce(r.total,0)-coalesce(e.total,0)
                FROM months m LEFT JOIN revenue r USING(month_start) LEFT JOIN expenses e USING(month_start)
              UNION ALL
              SELECT 'monthly_payments','Paiements reçus (DH)',to_char(date_trunc('month',date_paiement),'YYYY-MM'),sum(montant)::numeric
                FROM PAIEMENT_EXPEDITION WHERE type_operation='PAIEMENT'
                  AND date_paiement >= date_trunc('month',CURRENT_DATE)-interval '11 months'
               GROUP BY 3
            ) SELECT metric_key,series_name,category,metric_value FROM history ORDER BY category,metric_key,series_name
            """, null);
    }

    private DashboardChartData read(String sql, Long farmId) {
        Map<String, List<DashboardChartData.Point>> result = new LinkedHashMap<>();
        try (Connection connection = getConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
            if (farmId != null) {
                statement.setLong(1, farmId);
                statement.setLong(2, farmId);
                statement.setLong(3, farmId);
            }
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    String key = rows.getString("metric_key");
                    BigDecimal value = rows.getBigDecimal("metric_value");
                    result.computeIfAbsent(key, ignored -> new ArrayList<>()).add(
                            new DashboardChartData.Point(rows.getString("series_name"),
                                    rows.getString("category"), value));
                }
            }
            return new DashboardChartData(result);
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture des historiques analytiques.", e);
        }
    }

    @Override
    public Map<String, Object> findRichSnapshot(String space, Long farmId,
                                                java.time.LocalDate debut, java.time.LocalDate fin) {
        java.time.LocalDate start = debut != null ? debut : java.time.LocalDate.now().minusDays(29);
        java.time.LocalDate end = fin != null ? fin : java.time.LocalDate.now();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("debut", start);
        out.put("fin", end);
        out.put("farmId", farmId);
        try (Connection conn = getConnection()) {
            out.put("farms", queryFarms(conn));
            switch (space == null ? "" : space.toUpperCase(java.util.Locale.ROOT)) {
                case "RH" -> fillRhSnapshot(conn, out, farmId, start, end);
                case "ADMIN" -> fillAdminSnapshot(conn, out, farmId, start, end);
                case "COMPTABLE" -> fillComptableSnapshot(conn, out, farmId, start, end);
                case "RESPONSABLE" -> fillResponsableSnapshot(conn, out, farmId, start, end);
                default -> {}
            }
        } catch (SQLException e) {
            throw new DatabaseException("Erreur lecture des statistiques détaillées " + space, e);
        }
        return out;
    }

    private List<com.orangia.model.Ferme> queryFarms(Connection conn) throws SQLException {
        List<com.orangia.model.Ferme> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id_ferme, code_ferme, nom_ferme, statut FROM FERME ORDER BY nom_ferme ASC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                com.orangia.model.Ferme f = new com.orangia.model.Ferme();
                f.setIdFerme(rs.getLong("id_ferme"));
                f.setCodeFerme(rs.getString("code_ferme"));
                f.setNomFerme(rs.getString("nom_ferme"));
                f.setStatut(rs.getString("statut"));
                list.add(f);
            }
        }
        return list;
    }

    private void fillRhSnapshot(Connection conn, Map<String, Object> out, Long farmId,
                                java.time.LocalDate start, java.time.LocalDate end) throws SQLException {
        String farmFilterOuv = farmId == null ? "" : " AND a.id_ferme = " + farmId;
        String farmFilterFiche = farmId == null ? "" : " AND f.id_ferme = " + farmId;
        String farmFilterSal = farmId == null ? "" : " AND s.id_ferme = " + farmId;

        long totalActifs = queryLong(conn, """
            WITH aff AS (
              SELECT DISTINCT ON (id_ouvrier) id_ouvrier, id_ferme
                FROM AFFECTATION_OUVRIER
               WHERE date_debut <= CURRENT_DATE AND (date_fin IS NULL OR date_fin >= CURRENT_DATE)
               ORDER BY id_ouvrier, date_debut DESC, id_affectation DESC
            )
            SELECT COUNT(*) FROM OUVRIER o LEFT JOIN aff a ON a.id_ouvrier = o.id_ouvrier
             WHERE o.statut = 'ACTIF'""" + farmFilterOuv);
        out.put("effectifActif", totalActifs);

        long presents = queryLong(conn, """
            SELECT COUNT(*) FROM PRESENCE p JOIN FICHE_PRESENCE f ON f.id_fiche = p.id_fiche
             WHERE p.date_presence BETWEEN ? AND ?
               AND p.statut_presence IN ('PRESENT','RETARD','PARTIEL')""" + farmFilterFiche, start, end);
        long absents = queryLong(conn, """
            SELECT COUNT(*) FROM PRESENCE p JOIN FICHE_PRESENCE f ON f.id_fiche = p.id_fiche
             WHERE p.date_presence BETWEEN ? AND ?
               AND p.statut_presence = 'ABSENT'""" + farmFilterFiche, start, end);
        long presentsJour = queryLong(conn, """
            SELECT COUNT(*) FROM PRESENCE p JOIN FICHE_PRESENCE f ON f.id_fiche = p.id_fiche
             WHERE p.date_presence = CURRENT_DATE
               AND p.statut_presence IN ('PRESENT','RETARD','PARTIEL')""" + farmFilterFiche);
        long absentsJour = queryLong(conn, """
            SELECT COUNT(*) FROM PRESENCE p JOIN FICHE_PRESENCE f ON f.id_fiche = p.id_fiche
             WHERE p.date_presence = CURRENT_DATE
               AND p.statut_presence = 'ABSENT'""" + farmFilterFiche);
        out.put("presentsPeriode", presents);
        out.put("absentsPeriode", absents);
        out.put("presentsJour", presentsJour);
        out.put("absentsJour", absentsJour);

        BigDecimal masseSalariale = queryDecimal(conn, """
            SELECT COALESCE(SUM(s.montant_total), 0) FROM SALAIRE s
             WHERE s.periode_debut <= ? AND s.periode_fin >= ?""" + farmFilterSal, end, start);
        BigDecimal totalPrimes = queryDecimal(conn, """
            SELECT COALESCE(SUM(s.montant_prime), 0) FROM SALAIRE s
             WHERE s.periode_debut <= ? AND s.periode_fin >= ?""" + farmFilterSal, end, start);
        BigDecimal totalPaye = queryDecimal(conn, """
            SELECT COALESCE(SUM(ps.montant_paye), 0) FROM PAIEMENT_SALAIRE ps
              JOIN SALAIRE s ON s.id_salaire = ps.id_salaire
             WHERE ps.date_paiement BETWEEN ? AND ?""" + farmFilterSal, start, end);
        BigDecimal totalRib = queryDecimal(conn, """
            SELECT COALESCE(SUM(ps.montant_paye), 0) FROM PAIEMENT_SALAIRE ps
              JOIN SALAIRE s ON s.id_salaire = ps.id_salaire
             WHERE ps.date_paiement BETWEEN ? AND ?
               AND UPPER(COALESCE(ps.mode_paiement,'')) LIKE '%VIREMENT%'""" + farmFilterSal, start, end);
        BigDecimal totalEspece = totalPaye.subtract(totalRib).max(BigDecimal.ZERO);
        out.put("masseSalariale", masseSalariale);
        out.put("totalPrimes", totalPrimes);
        out.put("totalPaye", totalPaye);
        out.put("totalRib", totalRib);
        out.put("totalEspece", totalEspece);

        // Breakdown by worker type (with safe fallback to TARIF_OUVRIER if column missing)
        List<DashboardChartData.Point> byType = queryBreakdownSafe(conn, """
            WITH aff AS (
              SELECT DISTINCT ON (id_ouvrier) id_ouvrier, id_ferme
                FROM AFFECTATION_OUVRIER
               WHERE date_debut <= CURRENT_DATE AND (date_fin IS NULL OR date_fin >= CURRENT_DATE)
               ORDER BY id_ouvrier, date_debut DESC, id_affectation DESC
            ), tar AS (
              SELECT DISTINCT ON (id_ouvrier) id_ouvrier, mode_remuneration
                FROM TARIF_OUVRIER ORDER BY id_ouvrier, date_debut DESC, id_tarif DESC
            )
            SELECT COALESCE(NULLIF(TRIM(o.type_remuneration),''), tar.mode_remuneration, o.type_contrat, 'JOURNALIER') AS label,
                   COUNT(*)::numeric AS val
              FROM OUVRIER o LEFT JOIN aff a ON a.id_ouvrier = o.id_ouvrier
              LEFT JOIN tar ON tar.id_ouvrier = o.id_ouvrier
             WHERE o.statut = 'ACTIF'""" + farmFilterOuv + " GROUP BY 1 ORDER BY val DESC");
        if (byType.isEmpty()) {
            byType = queryBreakdownSafe(conn, """
                WITH aff AS (
                  SELECT DISTINCT ON (id_ouvrier) id_ouvrier, id_ferme
                    FROM AFFECTATION_OUVRIER
                   WHERE date_debut <= CURRENT_DATE AND (date_fin IS NULL OR date_fin >= CURRENT_DATE)
                   ORDER BY id_ouvrier, date_debut DESC, id_affectation DESC
                )
                SELECT COALESCE(o.type_contrat, 'PERMANENT') AS label, COUNT(*)::numeric AS val
                  FROM OUVRIER o LEFT JOIN aff a ON a.id_ouvrier = o.id_ouvrier
                 WHERE o.statut = 'ACTIF'""" + farmFilterOuv + " GROUP BY 1 ORDER BY val DESC");
        }
        out.put("byType", byType);

        List<DashboardChartData.Point> byFerme = queryBreakdownSafe(conn, """
            WITH aff AS (
              SELECT DISTINCT ON (id_ouvrier) id_ouvrier, id_ferme
                FROM AFFECTATION_OUVRIER
               WHERE date_debut <= CURRENT_DATE AND (date_fin IS NULL OR date_fin >= CURRENT_DATE)
               ORDER BY id_ouvrier, date_debut DESC, id_affectation DESC
            )
            SELECT fe.nom_ferme AS label, COUNT(*)::numeric AS val
              FROM aff a JOIN OUVRIER o ON o.id_ouvrier = a.id_ouvrier
              JOIN FERME fe ON fe.id_ferme = a.id_ferme
             WHERE o.statut = 'ACTIF' GROUP BY fe.nom_ferme ORDER BY val DESC""");
        out.put("byFerme", byFerme);

        List<DashboardChartData.Point> byPoste = queryBreakdownSafe(conn, """
            WITH aff AS (
              SELECT DISTINCT ON (id_ouvrier) id_ouvrier, id_ferme
                FROM AFFECTATION_OUVRIER
               WHERE date_debut <= CURRENT_DATE AND (date_fin IS NULL OR date_fin >= CURRENT_DATE)
               ORDER BY id_ouvrier, date_debut DESC, id_affectation DESC
            )
            SELECT COALESCE(NULLIF(TRIM(o.poste),''), 'Non renseigné') AS label, COUNT(*)::numeric AS val
              FROM OUVRIER o LEFT JOIN aff a ON a.id_ouvrier = o.id_ouvrier
             WHERE o.statut = 'ACTIF'""" + farmFilterOuv + " GROUP BY 1 ORDER BY val DESC");
        out.put("byPoste", byPoste);

        List<DashboardChartData.Point> masseByFerme = queryBreakdownSafe(conn, """
            SELECT fe.nom_ferme AS label, COALESCE(SUM(s.montant_total), 0)::numeric AS val
              FROM SALAIRE s JOIN FERME fe ON fe.id_ferme = s.id_ferme
             WHERE s.periode_debut <= ? AND s.periode_fin >= ?
             GROUP BY fe.nom_ferme ORDER BY val DESC""", end, start);
        out.put("masseByFerme", masseByFerme);

        List<DashboardChartData.Point> presenceRateByFerme = queryBreakdownSafe(conn, """
            SELECT fe.nom_ferme AS label,
                   CASE WHEN COUNT(p.id_presence) = 0 THEN 0
                        ELSE ROUND((COUNT(*) FILTER (WHERE p.statut_presence IN ('PRESENT','RETARD','PARTIEL')) * 100.0)
                                   / COUNT(p.id_presence), 1)
                   END::numeric AS val
              FROM FERME fe
              LEFT JOIN FICHE_PRESENCE f ON f.id_ferme = fe.id_ferme AND f.date_fiche BETWEEN ? AND ?
              LEFT JOIN PRESENCE p ON p.id_fiche = f.id_fiche
             WHERE fe.statut = 'ACTIVE'
             GROUP BY fe.nom_ferme ORDER BY val DESC""", start, end);
        out.put("presenceRateByFerme", presenceRateByFerme);

        // Daily attendance trend
        out.put("dailyTrend", queryDailyTrend(conn, """
            SELECT d::date AS jour,
                   COALESCE(COUNT(*) FILTER (WHERE p.statut_presence IN ('PRESENT','RETARD','PARTIEL')), 0)::numeric AS val1,
                   COALESCE(COUNT(*) FILTER (WHERE p.statut_presence = 'ABSENT'), 0)::numeric AS val2
              FROM generate_series(?::date, ?::date, interval '1 day') d
              LEFT JOIN PRESENCE p ON p.date_presence = d::date
              LEFT JOIN FICHE_PRESENCE f ON f.id_fiche = p.id_fiche"""
                + (farmId == null ? "" : " AND f.id_ferme = " + farmId)
                + " GROUP BY 1 ORDER BY 1", start, end));
    }

    private void fillAdminSnapshot(Connection conn, Map<String, Object> out, Long farmId,
                                   java.time.LocalDate start, java.time.LocalDate end) throws SQLException {
        String fExp = farmId == null ? "" : " AND id_ferme = " + farmId;
        String fDep = farmId == null ? "" : " AND id_ferme = " + farmId;
        out.put("nbFermes", queryLong(conn, "SELECT COUNT(*) FROM FERME WHERE statut = 'ACTIVE'"));
        out.put("nbOuvriers", queryLong(conn, "SELECT COUNT(*) FROM OUVRIER WHERE statut = 'ACTIF'"));
        out.put("nbUsersActifs", queryLong(conn, "SELECT COUNT(*) FROM UTILISATEUR WHERE statut = 'ACTIF'"));
        out.put("nbParcelles", queryLong(conn, "SELECT COUNT(*) FROM PARCELLE" + (farmId == null ? "" : " WHERE id_ferme = " + farmId)));
        out.put("caConfirme", queryDecimal(conn, "SELECT COALESCE(SUM(montant_total),0) FROM EXPEDITION WHERE statut='CONFIRMEE' AND is_current=TRUE AND date_expedition BETWEEN ? AND ?" + fExp, start, end));
        out.put("totalDepenses", queryDecimal(conn, "SELECT COALESCE(SUM(montant),0) FROM DEPENSE WHERE statut='ENREGISTREE' AND date_depense BETWEEN ? AND ?" + fDep, start, end));
        out.put("totalRecoltes", queryDecimal(conn, "SELECT COALESCE(SUM(r.quantite_kg),0) FROM RECOLTE r JOIN PARCELLE p ON p.id_parcelle=r.id_parcelle WHERE r.statut='ENREGISTREE' AND r.date_recolte BETWEEN ? AND ?" + (farmId == null ? "" : " AND p.id_ferme=" + farmId), start, end));
        out.put("demandesAttente", queryLong(conn, "SELECT COUNT(*) FROM DEMANDE_DEPENSE WHERE statut='EN_ATTENTE'" + fDep));
        out.put("byRole", queryBreakdownSafe(conn, "SELECT r.nom_role AS label, COUNT(u.id_utilisateur)::numeric AS val FROM ROLE r LEFT JOIN UTILISATEUR u ON u.id_role=r.id_role GROUP BY r.nom_role ORDER BY val DESC"));
        out.put("byFerme", queryBreakdownSafe(conn, "SELECT fe.nom_ferme AS label, COALESCE(SUM(e.montant_total),0)::numeric AS val FROM FERME fe LEFT JOIN EXPEDITION e ON e.id_ferme=fe.id_ferme AND e.statut='CONFIRMEE' AND e.is_current=TRUE AND e.date_expedition BETWEEN ? AND ? GROUP BY fe.nom_ferme ORDER BY val DESC", start, end));
        out.put("activityByFerme", queryBreakdownSafe(conn, "SELECT fe.nom_ferme AS label, COUNT(j.id_action)::numeric AS val FROM FERME fe LEFT JOIN JOURNAL_ACTION j ON j.id_ferme=fe.id_ferme AND j.date_action::date BETWEEN ? AND ? GROUP BY fe.nom_ferme ORDER BY val DESC", start, end));
        out.put("dailyTrend", queryDailyTrend(conn, """
            SELECT d::date AS jour,
                   COALESCE((SELECT SUM(montant_total) FROM EXPEDITION WHERE statut='CONFIRMEE' AND is_current=TRUE AND date_expedition=d::date""" + fExp + """
                   ),0)::numeric AS val1,
                   COALESCE((SELECT SUM(montant) FROM DEPENSE WHERE statut='ENREGISTREE' AND date_depense=d::date""" + fDep + """
                   ),0)::numeric AS val2
              FROM generate_series(?::date, ?::date, interval '1 day') d ORDER BY 1""", start, end));
    }

    private void fillComptableSnapshot(Connection conn, Map<String, Object> out, Long farmId,
                                       java.time.LocalDate start, java.time.LocalDate end) throws SQLException {
        String fClause = farmId == null ? "" : " AND id_ferme = " + farmId;
        BigDecimal revenus = queryDecimal(conn, "SELECT COALESCE(SUM(montant_total),0) FROM EXPEDITION WHERE statut='CONFIRMEE' AND is_current=TRUE AND date_expedition BETWEEN ? AND ?" + fClause, start, end);
        BigDecimal depenses = queryDecimal(conn, "SELECT COALESCE(SUM(montant),0) FROM DEPENSE WHERE statut='ENREGISTREE' AND date_depense BETWEEN ? AND ?" + fClause, start, end);
        BigDecimal paiements = queryDecimal(conn, "SELECT COALESCE(SUM(p.montant),0) FROM PAIEMENT_EXPEDITION p JOIN EXPEDITION e ON e.id_expedition=p.id_expedition WHERE p.type_operation='PAIEMENT' AND p.date_paiement BETWEEN ? AND ?" + (farmId == null ? "" : " AND e.id_ferme=" + farmId), start, end);
        long expConfirmees = queryLong(conn, "SELECT COUNT(*) FROM EXPEDITION WHERE statut='CONFIRMEE' AND is_current=TRUE AND date_expedition BETWEEN ? AND ?" + fClause, start, end);
        long expAttente = queryLong(conn, "SELECT COUNT(*) FROM EXPEDITION WHERE statut IN ('EN_ATTENTE_CONFIRMATION','REVISION_EN_ATTENTE') AND is_current=TRUE" + fClause);
        out.put("revenus", revenus);
        out.put("depenses", depenses);
        out.put("soldeNet", revenus.subtract(depenses));
        out.put("paiementsRecus", paiements);
        out.put("expConfirmees", expConfirmees);
        out.put("expAttente", expAttente);
        out.put("byCategorie", queryBreakdownSafe(conn, "SELECT COALESCE(NULLIF(TRIM(categorie),''),'AUTRES') AS label, COALESCE(SUM(montant),0)::numeric AS val FROM DEPENSE WHERE statut='ENREGISTREE' AND date_depense BETWEEN ? AND ?" + fClause + " GROUP BY 1 ORDER BY val DESC", start, end));
        out.put("byFerme", queryBreakdownSafe(conn, "SELECT fe.nom_ferme AS label, COALESCE(SUM(e.montant_total),0)::numeric AS val FROM FERME fe LEFT JOIN EXPEDITION e ON e.id_ferme=fe.id_ferme AND e.statut='CONFIRMEE' AND e.is_current=TRUE AND e.date_expedition BETWEEN ? AND ? GROUP BY fe.nom_ferme ORDER BY val DESC", start, end));
        out.put("topClients", queryBreakdownSafe(conn, "SELECT c.nom_client AS label, COALESCE(SUM(e.montant_total),0)::numeric AS val FROM CLIENT c JOIN EXPEDITION e ON e.id_client=c.id_client WHERE e.statut='CONFIRMEE' AND e.is_current=TRUE AND e.date_expedition BETWEEN ? AND ?" + (farmId == null ? "" : " AND e.id_ferme=" + farmId) + " GROUP BY c.nom_client ORDER BY val DESC LIMIT 7", start, end));
        out.put("dailyTrend", queryDailyTrend(conn, """
            SELECT d::date AS jour,
                   COALESCE((SELECT SUM(montant_total) FROM EXPEDITION WHERE statut='CONFIRMEE' AND is_current=TRUE AND date_expedition=d::date""" + fClause + """
                   ),0)::numeric AS val1,
                   COALESCE((SELECT SUM(montant) FROM DEPENSE WHERE statut='ENREGISTREE' AND date_depense=d::date""" + fClause + """
                   ),0)::numeric AS val2
              FROM generate_series(?::date, ?::date, interval '1 day') d ORDER BY 1""", start, end));
    }

    private void fillResponsableSnapshot(Connection conn, Map<String, Object> out, Long farmId,
                                         java.time.LocalDate start, java.time.LocalDate end) throws SQLException {
        long fid = farmId == null ? 0 : farmId;
        out.put("recoltesJour", queryLong(conn, "SELECT COUNT(*) FROM RECOLTE r JOIN PARCELLE p ON p.id_parcelle=r.id_parcelle WHERE p.id_ferme=? AND r.date_recolte=CURRENT_DATE AND r.statut='ENREGISTREE'", fid));
        out.put("recoltesPeriodeKg", queryDecimal(conn, "SELECT COALESCE(SUM(r.quantite_kg),0) FROM RECOLTE r JOIN PARCELLE p ON p.id_parcelle=r.id_parcelle WHERE p.id_ferme=? AND r.date_recolte BETWEEN ? AND ? AND r.statut='ENREGISTREE'", fid, start, end));
        out.put("expeditionsPeriodeKg", queryDecimal(conn, "SELECT COALESCE(SUM(quantite_kg),0) FROM EXPEDITION WHERE id_ferme=? AND is_current=TRUE AND date_expedition BETWEEN ? AND ?", fid, start, end));
        out.put("presentsJour", queryLong(conn, "SELECT COUNT(*) FROM PRESENCE pr JOIN FICHE_PRESENCE f ON f.id_fiche=pr.id_fiche WHERE f.id_ferme=? AND pr.date_presence=CURRENT_DATE AND pr.statut_presence IN ('PRESENT','RETARD','PARTIEL')", fid));
        out.put("absentsJour", queryLong(conn, "SELECT COUNT(*) FROM PRESENCE pr JOIN FICHE_PRESENCE f ON f.id_fiche=pr.id_fiche WHERE f.id_ferme=? AND pr.date_presence=CURRENT_DATE AND pr.statut_presence='ABSENT'", fid));
        out.put("byParcelle", queryBreakdownSafe(conn, "SELECT p.nom_parcelle AS label, COALESCE(SUM(r.quantite_kg),0)::numeric AS val FROM PARCELLE p LEFT JOIN RECOLTE r ON r.id_parcelle=p.id_parcelle AND r.statut='ENREGISTREE' AND r.date_recolte BETWEEN ? AND ? WHERE p.id_ferme=? GROUP BY p.nom_parcelle ORDER BY val DESC", start, end, fid));
        out.put("byStatutPresence", queryBreakdownSafe(conn, "SELECT pr.statut_presence AS label, COUNT(*)::numeric AS val FROM PRESENCE pr JOIN FICHE_PRESENCE f ON f.id_fiche=pr.id_fiche WHERE f.id_ferme=? AND pr.date_presence BETWEEN ? AND ? GROUP BY 1 ORDER BY val DESC", fid, start, end));
        out.put("dailyTrend", queryDailyTrend(conn, """
            SELECT d::date AS jour,
                   COALESCE((SELECT SUM(r.quantite_kg) FROM RECOLTE r JOIN PARCELLE p ON p.id_parcelle=r.id_parcelle WHERE p.id_ferme=""" + fid + """
                    AND r.statut='ENREGISTREE' AND r.date_recolte=d::date),0)::numeric AS val1,
                   COALESCE((SELECT SUM(quantite_kg) FROM EXPEDITION WHERE id_ferme=""" + fid + """
                    AND is_current=TRUE AND date_expedition=d::date),0)::numeric AS val2
              FROM generate_series(?::date, ?::date, interval '1 day') d ORDER BY 1""", start, end));
    }

    private long queryLong(Connection conn, String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bindArgs(ps, args);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }

    private BigDecimal queryDecimal(Connection conn, String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bindArgs(ps, args);
            try (ResultSet rs = ps.executeQuery()) {
                BigDecimal v = rs.next() ? rs.getBigDecimal(1) : null;
                return v != null ? v : BigDecimal.ZERO;
            }
        }
    }

    private List<DashboardChartData.Point> queryBreakdownSafe(Connection conn, String sql, Object... args) {
        List<DashboardChartData.Point> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bindArgs(ps, args);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BigDecimal val = rs.getBigDecimal("val");
                    out.add(new DashboardChartData.Point("", rs.getString("label"), val != null ? val : BigDecimal.ZERO));
                }
            }
        } catch (SQLException ignored) {
            return List.of();
        }
        return out;
    }

    private List<double[]> queryDailyTrend(Connection conn, String sql, java.time.LocalDate start, java.time.LocalDate end) {
        List<double[]> out = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDate(1, java.sql.Date.valueOf(start));
            ps.setDate(2, java.sql.Date.valueOf(end));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    java.sql.Date d = rs.getDate("jour");
                    double v1 = rs.getDouble("val1");
                    double v2 = rs.getDouble("val2");
                    out.add(new double[]{d == null ? 0 : d.toLocalDate().toEpochDay(), v1, v2});
                }
            }
        } catch (SQLException ignored) {
            return List.of();
        }
        return out;
    }

    private void bindArgs(PreparedStatement ps, Object... args) throws SQLException {
        for (int i = 0; i < args.length; i++) {
            Object a = args[i];
            if (a instanceof java.time.LocalDate d) ps.setDate(i + 1, java.sql.Date.valueOf(d));
            else if (a instanceof Long l) ps.setLong(i + 1, l);
            else ps.setObject(i + 1, a);
        }
    }
}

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
}

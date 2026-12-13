package com.orangia.dao.impl;

import com.orangia.dao.interfaces.SauvegardeDAO;
import com.orangia.database.BaseDAO;
import com.orangia.model.RestaurationSauvegarde;
import com.orangia.model.Sauvegarde;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class SauvegardeDAOImpl extends BaseDAO implements SauvegardeDAO {
    private static final String SELECT = "SELECT id_sauvegarde, nom_fichier, chemin_fichier, type_sauvegarde, etat, taille_octets, date_debut, date_fin, message_erreur, declenchee_par FROM SAUVEGARDE ";

    @Override public Sauvegarde save(Sauvegarde s) {
        String sql = "INSERT INTO SAUVEGARDE(nom_fichier,chemin_fichier,type_sauvegarde,etat,taille_octets,date_debut,date_fin,message_erreur,declenchee_par) VALUES(?,?,?,?,?,?,?,?,?) RETURNING id_sauvegarde";
        try (Connection c = getConnection(); PreparedStatement p = c.prepareStatement(sql)) {
            p.setString(1,s.nomFichier()); p.setString(2,s.cheminFichier()); p.setString(3,s.type()); p.setString(4,s.etat());
            if (s.tailleOctets()==null) p.setNull(5,java.sql.Types.BIGINT); else p.setLong(5,s.tailleOctets());
            p.setTimestamp(6,s.dateDebut()==null?Timestamp.from(OffsetDateTime.now().toInstant()):Timestamp.from(s.dateDebut().toInstant()));
            setTimestamp(p,7,s.dateFin()); p.setString(8,s.messageErreur());
            if (s.declencheePar()==null) p.setNull(9,java.sql.Types.BIGINT); else p.setLong(9,s.declencheePar());
            try (ResultSet r=p.executeQuery()) { if (!r.next()) throw new SQLException("ID de sauvegarde absent."); return new Sauvegarde(r.getLong(1),s.nomFichier(),s.cheminFichier(),s.type(),s.etat(),s.tailleOctets(),s.dateDebut(),s.dateFin(),s.messageErreur(),s.declencheePar()); }
        } catch(SQLException e) { throw new IllegalStateException("Enregistrement de sauvegarde impossible.",e); }
    }

    @Override public void update(Sauvegarde s) {
        String sql = "UPDATE SAUVEGARDE SET etat=?, taille_octets=?, date_fin=?, message_erreur=? WHERE id_sauvegarde=?";
        try (Connection c=getConnection(); PreparedStatement p=c.prepareStatement(sql)) {
            p.setString(1,s.etat()); if(s.tailleOctets()==null)p.setNull(2,java.sql.Types.BIGINT);else p.setLong(2,s.tailleOctets());
            setTimestamp(p,3,s.dateFin()); p.setString(4,s.messageErreur()); p.setLong(5,s.id());
            if(p.executeUpdate()!=1) throw new SQLException("Sauvegarde introuvable.");
        } catch(SQLException e){ throw new IllegalStateException("Mise à jour du statut de sauvegarde impossible.",e); }
    }

    @Override public Optional<Sauvegarde> findById(Long id) {
        if(id==null)return Optional.empty();
        return query(SELECT+"WHERE id_sauvegarde=?", p->p.setLong(1,id));
    }
    @Override public List<Sauvegarde> findAll() { return queryAll(SELECT+"ORDER BY date_debut DESC, id_sauvegarde DESC", p->{ }); }
    @Override public List<Sauvegarde> findSuccessful() { return queryList(SELECT+"WHERE etat='REUSSIE' ORDER BY date_debut DESC, id_sauvegarde DESC", p->{ }); }
    @Override public boolean hasSuccessfulAutomaticOn(LocalDate date) {
        String sql="SELECT 1 FROM SAUVEGARDE WHERE type_sauvegarde='AUTOMATIQUE' AND etat='REUSSIE' AND date_debut::date=? LIMIT 1";
        try(Connection c=getConnection();PreparedStatement p=c.prepareStatement(sql)){p.setDate(1,Date.valueOf(date));try(ResultSet r=p.executeQuery()){return r.next();}}
        catch(SQLException e){throw new IllegalStateException("Vérification de la sauvegarde quotidienne impossible.",e);}
    }
    @Override public void delete(Long id) {
        try(Connection c=getConnection();PreparedStatement p=c.prepareStatement("DELETE FROM SAUVEGARDE WHERE id_sauvegarde=? AND etat='REUSSIE'")){
            p.setLong(1,id); p.executeUpdate();
        }catch(SQLException e){throw new IllegalStateException("Suppression des métadonnées de sauvegarde impossible.",e);}
    }
    @Override public boolean isUsedByRestoration(Long id) {
        try(Connection c=getConnection();PreparedStatement p=c.prepareStatement(
                "SELECT 1 FROM RESTAURATION_SAUVEGARDE WHERE id_sauvegarde=? LIMIT 1")) {
            p.setLong(1,id);
            try(ResultSet r=p.executeQuery()){return r.next();}
        } catch(SQLException e) {
            throw new IllegalStateException("Vérification de l'usage d'une sauvegarde impossible.",e);
        }
    }
    @Override public RestaurationSauvegarde saveRestauration(RestaurationSauvegarde r) {
        String sql="INSERT INTO RESTAURATION_SAUVEGARDE(id_sauvegarde,id_utilisateur,etat,date_debut,date_fin,message_erreur) VALUES(?,?,?,?,?,?) RETURNING id_restauration";
        try(Connection c=getConnection();PreparedStatement p=c.prepareStatement(sql)){
            p.setLong(1,r.idSauvegarde());p.setLong(2,r.idUtilisateur());p.setString(3,r.etat());setTimestamp(p,4,r.debut());setTimestamp(p,5,r.fin());p.setString(6,r.messageErreur());
            try(ResultSet rs=p.executeQuery()){if(!rs.next())throw new SQLException("ID restauration absent.");return new RestaurationSauvegarde(rs.getLong(1),r.idSauvegarde(),r.idUtilisateur(),r.etat(),r.debut(),r.fin(),r.messageErreur());}
        }catch(SQLException e){throw new IllegalStateException("Journalisation de la restauration impossible.",e);}
    }
    @Override public void updateRestauration(RestaurationSauvegarde r) {
        try(Connection c=getConnection();PreparedStatement p=c.prepareStatement("UPDATE RESTAURATION_SAUVEGARDE SET etat=?,date_fin=?,message_erreur=? WHERE id_restauration=?")){
            p.setString(1,r.etat());setTimestamp(p,2,r.fin());p.setString(3,r.messageErreur());p.setLong(4,r.id());p.executeUpdate();
        }catch(SQLException e){throw new IllegalStateException("Mise à jour du journal de restauration impossible.",e);}
    }
    @Override public List<RestaurationSauvegarde> findRestaurations() {
        String sql="SELECT id_restauration,id_sauvegarde,id_utilisateur,etat,date_debut,date_fin,message_erreur FROM RESTAURATION_SAUVEGARDE ORDER BY date_debut DESC";
        List<RestaurationSauvegarde> rows=new ArrayList<>();
        try(Connection c=getConnection();PreparedStatement p=c.prepareStatement(sql);ResultSet r=p.executeQuery()){
            while(r.next())rows.add(new RestaurationSauvegarde(r.getLong(1),r.getLong(2),r.getLong(3),r.getString(4),offset(r.getTimestamp(5)),offset(r.getTimestamp(6)),r.getString(7)));
            return rows;
        }catch(SQLException e){throw new IllegalStateException("Lecture de l'historique de restauration impossible.",e);}
    }

    private Optional<Sauvegarde> query(String sql, Binder binder) {
        List<Sauvegarde> result=queryList(sql,binder);return result.stream().findFirst();
    }
    private List<Sauvegarde> queryAll(String sql, Binder binder) { return queryList(sql,binder); }
    private List<Sauvegarde> queryList(String sql, Binder binder) {
        List<Sauvegarde> rows=new ArrayList<>();
        try(Connection c=getConnection();PreparedStatement p=c.prepareStatement(sql)){binder.bind(p);try(ResultSet r=p.executeQuery()){while(r.next())rows.add(map(r));}return rows;}
        catch(SQLException e){throw new IllegalStateException("Lecture des sauvegardes impossible.",e);}
    }
    private Sauvegarde map(ResultSet r)throws SQLException{return new Sauvegarde(r.getLong("id_sauvegarde"),r.getString("nom_fichier"),r.getString("chemin_fichier"),r.getString("type_sauvegarde"),r.getString("etat"),nullableLong(r,"taille_octets"),offset(r.getTimestamp("date_debut")),offset(r.getTimestamp("date_fin")),r.getString("message_erreur"),nullableLong(r,"declenchee_par"));}
    private static Long nullableLong(ResultSet r,String name)throws SQLException{long v=r.getLong(name);return r.wasNull()?null:v;}
    private static OffsetDateTime offset(Timestamp t){return t==null?null:t.toInstant().atOffset(OffsetDateTime.now().getOffset());}
    private static void setTimestamp(PreparedStatement p,int i,OffsetDateTime t)throws SQLException{if(t==null)p.setNull(i,java.sql.Types.TIMESTAMP_WITH_TIMEZONE);else p.setTimestamp(i,Timestamp.from(t.toInstant()));}
    @FunctionalInterface private interface Binder{void bind(PreparedStatement p)throws SQLException;}
}

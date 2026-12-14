package com.orangia.dao.interfaces;

import com.orangia.model.DemandeCorrection;
import java.util.List;
import java.util.Optional;
import java.sql.Connection;

public interface DemandeCorrectionDAO {

    DemandeCorrection save(DemandeCorrection demande);
    DemandeCorrection save(DemandeCorrection demande, Connection connection);

    void update(DemandeCorrection demande);

    Optional<DemandeCorrection> findById(Long idDemandeCorrection);

    Optional<DemandeCorrection> findByIdForUpdate(Long idDemandeCorrection, Connection connection);

    void update(DemandeCorrection demande, Connection connection);

    List<DemandeCorrection> findByPresenceId(Long idPresence);

    boolean hasPendingForPresence(Long idPresence);

    boolean hasPendingForPresence(Long idPresence, Connection connection);

    List<DemandeCorrection> findByStatut(String statut);

    List<DemandeCorrection> findAll();
}

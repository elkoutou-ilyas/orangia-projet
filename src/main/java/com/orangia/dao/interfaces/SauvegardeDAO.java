package com.orangia.dao.interfaces;

import com.orangia.model.RestaurationSauvegarde;
import com.orangia.model.Sauvegarde;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SauvegardeDAO {
    Sauvegarde save(Sauvegarde sauvegarde);
    void update(Sauvegarde sauvegarde);
    Optional<Sauvegarde> findById(Long id);
    List<Sauvegarde> findAll();
    List<Sauvegarde> findSuccessful();
    boolean hasSuccessfulAutomaticOn(LocalDate date);
    void delete(Long id);
    boolean isUsedByRestoration(Long id);
    RestaurationSauvegarde saveRestauration(RestaurationSauvegarde restauration);
    void updateRestauration(RestaurationSauvegarde restauration);
    List<RestaurationSauvegarde> findRestaurations();
}

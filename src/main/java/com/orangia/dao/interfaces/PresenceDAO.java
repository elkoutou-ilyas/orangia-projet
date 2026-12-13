package com.orangia.dao.interfaces;

import com.orangia.model.Presence;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.sql.Connection;

public interface PresenceDAO {

    Presence save(Presence presence);
    Presence save(Presence presence, Connection connection);

    void update(Presence presence);

    Optional<Presence> findById(Long idPresence);

    Optional<Presence> findByIdForUpdate(Long idPresence, Connection connection);

    void update(Presence presence, Connection connection);

    Optional<Presence> findByOuvrierAndDate(Long idOuvrier, LocalDate datePresence);
    Optional<Presence> findByOuvrierAndDateForUpdate(Long idOuvrier, LocalDate datePresence, Connection connection);

    List<Presence> findByOuvrierId(Long idOuvrier);

    /** Présences rattachées à une fiche validée par RH, seules admissibles au calcul salarial. */
    List<Presence> findValidatedByOuvrierId(Long idOuvrier);

    List<Presence> findByFicheId(Long idFiche);

    List<Presence> findByFermeId(Long idFerme);

    List<Presence> findByDate(LocalDate datePresence);

    List<Presence> findByPeriod(LocalDate dateDebut, LocalDate dateFin);
}

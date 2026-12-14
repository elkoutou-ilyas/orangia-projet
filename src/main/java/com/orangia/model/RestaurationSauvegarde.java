package com.orangia.model;

import java.time.OffsetDateTime;

public record RestaurationSauvegarde(Long id, Long idSauvegarde, Long idUtilisateur,
                                     String etat, OffsetDateTime debut, OffsetDateTime fin,
                                     String messageErreur) { }

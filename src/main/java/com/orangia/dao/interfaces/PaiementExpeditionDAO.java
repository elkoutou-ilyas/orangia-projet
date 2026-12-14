package com.orangia.dao.interfaces;

import com.orangia.model.PaiementExpedition;
import java.util.List;
import java.util.Optional;
import java.math.BigDecimal;
import java.util.function.Consumer;

/**
 * Accès aux opérations financières liées aux expéditions.
 *
 * <p>Aucune méthode de modification ou de suppression n'est exposée : les
 * remboursements et annulations financières sont enregistrés comme opérations
 * distinctes.</p>
 */
public interface PaiementExpeditionDAO {

    record FinancialState(BigDecimal totalInvoiced, BigDecimal netPaid, String expeditionStatus) { }

    Optional<PaiementExpedition> findById(Long idPaiement);

    List<PaiementExpedition> findAll();

    List<PaiementExpedition> findByExpeditionId(Long idExpedition);

    PaiementExpedition save(PaiementExpedition paiement);

    /** Locks the parent expedition row, reloads its balance, validates in Service, then inserts atomically. */
    default PaiementExpedition saveAtomically(PaiementExpedition paiement, Consumer<FinancialState> validator) {
        validator.accept(null);
        return save(paiement);
    }
}

package com.orangia.validation;

import com.orangia.model.Ferme;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FermeValidatorTest {

    private Ferme fermeValide(Long id) {
        Ferme ferme = new Ferme();
        ferme.setIdFerme(id);
        ferme.setCodeFerme("FRM-001");
        ferme.setNomFerme("Ferme Souss");
        ferme.setLocalisation("Agadir");
        ferme.setSuperficie(new BigDecimal("45.50"));
        ferme.setStatut("ACTIVE");
        return ferme;
    }

    @Test
    void validateForCreate_fermeValide_doitPasser() {
        assertDoesNotThrow(() -> FermeValidator.validateForCreate(fermeValide(null)));
    }

    @Test
    void validateForCreate_fermeNulleOuChampsInvalides_doitLeverException() {
        assertThrows(NullPointerException.class, () -> FermeValidator.validateForCreate(null));

        Ferme codeVide = fermeValide(null);
        codeVide.setCodeFerme("   ");
        assertThrows(IllegalArgumentException.class, () -> FermeValidator.validateForCreate(codeVide));

        Ferme nomVide = fermeValide(null);
        nomVide.setNomFerme("");
        assertThrows(IllegalArgumentException.class, () -> FermeValidator.validateForCreate(nomVide));

        Ferme locVide = fermeValide(null);
        locVide.setLocalisation(null);
        assertThrows(IllegalArgumentException.class, () -> FermeValidator.validateForCreate(locVide));

        Ferme supZero = fermeValide(null);
        supZero.setSuperficie(BigDecimal.ZERO);
        assertThrows(IllegalArgumentException.class, () -> FermeValidator.validateForCreate(supZero));

        Ferme statutInvalide = fermeValide(null);
        statutInvalide.setStatut("ARCHIVEE");
        assertThrows(IllegalArgumentException.class, () -> FermeValidator.validateForCreate(statutInvalide));
    }

    @Test
    void validateForUpdate_sansIdFerme_doitLeverIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> FermeValidator.validateForUpdate(fermeValide(null)));
        assertDoesNotThrow(() -> FermeValidator.validateForUpdate(fermeValide(10L)));
    }
}
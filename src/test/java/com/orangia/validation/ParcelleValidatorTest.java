package com.orangia.validation;

import com.orangia.model.Parcelle;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ParcelleValidatorTest {

    private Parcelle parcelleValide(Long idParcelle, Long idFerme) {
        Parcelle parcelle = new Parcelle();
        parcelle.setIdParcelle(idParcelle);
        parcelle.setIdFerme(idFerme);
        parcelle.setCodeParcelle("PCL-001");
        parcelle.setNomParcelle("Parcelle Agrumes Nord");
        parcelle.setSuperficie(new BigDecimal("12.00"));
        parcelle.setVarieteOrange("Navel");
        parcelle.setNombreArbres(400);
        parcelle.setAnneePlantation(2021);
        parcelle.setStatut("ACTIVE");
        return parcelle;
    }

    @Test
    void validateForCreate_parcelleValide_doitPasser() {
        assertDoesNotThrow(() -> ParcelleValidator.validateForCreate(parcelleValide(null, 1L)));
    }

    @Test
    void validateForCreate_donneesInvalides_doitLeverException() {
        assertThrows(NullPointerException.class, () -> ParcelleValidator.validateForCreate(null));

        Parcelle sansFerme = parcelleValide(null, null);
        assertThrows(IllegalArgumentException.class, () -> ParcelleValidator.validateForCreate(sansFerme));

        Parcelle codeVide = parcelleValide(null, 1L);
        codeVide.setCodeParcelle("  ");
        assertThrows(IllegalArgumentException.class, () -> ParcelleValidator.validateForCreate(codeVide));

        Parcelle nomVide = parcelleValide(null, 1L);
        nomVide.setNomParcelle("");
        assertThrows(IllegalArgumentException.class, () -> ParcelleValidator.validateForCreate(nomVide));

        Parcelle supNegative = parcelleValide(null, 1L);
        supNegative.setSuperficie(new BigDecimal("-0.50"));
        assertThrows(IllegalArgumentException.class, () -> ParcelleValidator.validateForCreate(supNegative));

        Parcelle arbresNegatifs = parcelleValide(null, 1L);
        arbresNegatifs.setNombreArbres(-1);
        assertThrows(IllegalArgumentException.class, () -> ParcelleValidator.validateForCreate(arbresNegatifs));

        Parcelle statutKO = parcelleValide(null, 1L);
        statutKO.setStatut("INCONNUE");
        assertThrows(IllegalArgumentException.class, () -> ParcelleValidator.validateForCreate(statutKO));
    }

    @Test
    void validateForUpdate_sansIdParcelle_doitLeverIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> ParcelleValidator.validateForUpdate(parcelleValide(null, 1L)));
        assertDoesNotThrow(() -> ParcelleValidator.validateForUpdate(parcelleValide(5L, 1L)));
    }
}
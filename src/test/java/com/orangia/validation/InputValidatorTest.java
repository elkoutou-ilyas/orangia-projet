package com.orangia.validation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class InputValidatorTest {

    @Test
    @DisplayName("isBlank reconnaît null, vide et espaces")
    void should_detect_blank_when_value_is_null_empty_or_whitespace() {
        assertAll(
                () -> assertTrue(InputValidator.isBlank(null)),
                () -> assertTrue(InputValidator.isBlank("")),
                () -> assertTrue(InputValidator.isBlank("   ")),
                () -> assertFalse(InputValidator.isBlank("x")),
                () -> assertFalse(InputValidator.isBlank(" x "))
        );
    }

    @Test
    @DisplayName("requireNonBlank retourne la valeur nettoyée ou lève IllegalArgumentException")
    void should_require_non_blank_and_trim() {
        assertEquals("valeur", InputValidator.requireNonBlank("  valeur  ", "champ"));
        assertThrows(IllegalArgumentException.class,
                () -> InputValidator.requireNonBlank(" ", "champ obligatoire"));
        assertThrows(IllegalArgumentException.class,
                () -> InputValidator.requireNonBlank(null, "champ obligatoire"));
    }

    @Test
    @DisplayName("requireMaxLength et requireLengthBetween contrôlent les bornes")
    void should_enforce_length_constraints() {
        assertAll(
                () -> assertEquals("abc", InputValidator.requireMaxLength(" abc ", 3, "code")),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> InputValidator.requireMaxLength("abcd", 3, "code")),
                () -> assertEquals("abc", InputValidator.requireLengthBetween("abc", 3, 5, "code")),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> InputValidator.requireLengthBetween("ab", 3, 5, "code")),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> InputValidator.requireLengthBetween("abcdef", 3, 5, "code"))
        );
    }

    @Test
    @DisplayName("Les emails et téléphones facultatifs sont validés quand renseignés")
    void should_validate_optional_email_and_phone() {
        assertAll(
                () -> assertTrue(InputValidator.isValidEmail(null)),
                () -> assertTrue(InputValidator.isValidEmail(" ")),
                () -> assertTrue(InputValidator.isValidEmail("test@orangia.ma")),
                () -> assertFalse(InputValidator.isValidEmail("sans-arobase")),
                () -> assertFalse(InputValidator.isValidEmail("a@b")),
                () -> assertTrue(InputValidator.isValidTelephone(null)),
                () -> assertTrue(InputValidator.isValidTelephone("+212 6 00 00 00 00")),
                () -> assertTrue(InputValidator.isValidTelephone("0600000000")),
                () -> assertFalse(InputValidator.isValidTelephone("abc")),
                () -> assertFalse(InputValidator.isValidTelephone("123"))
        );
    }

    @Test
    @DisplayName("Les montants négatifs et positifs sont contrôlés")
    void should_validate_amount_signs() {
        assertAll(
                () -> assertEquals(BigDecimal.ZERO,
                        InputValidator.requireNonNegativeAmount(BigDecimal.ZERO, "montant")),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> InputValidator.requireNonNegativeAmount(new BigDecimal("-0.01"), "montant")),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> InputValidator.requireNonNegativeAmount(null, "montant")),
                () -> assertEquals(new BigDecimal("1"),
                        InputValidator.requirePositiveAmount(BigDecimal.ONE, "montant")),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> InputValidator.requirePositiveAmount(BigDecimal.ZERO, "montant"))
        );
    }

    @Test
    @DisplayName("Les dates futures et entiers négatifs sont refusés")
    void should_reject_future_date_and_negative_integer() {
        assertAll(
                () -> assertDoesNotThrow(() ->
                        InputValidator.requireNotFuture(LocalDate.now().minusDays(1), "date")),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> InputValidator.requireNotFuture(LocalDate.now().plusDays(1), "date")),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> InputValidator.requireNotFuture(null, "date")),
                () -> assertEquals(0, InputValidator.requireNonNegativeInt(0, "seuil")),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> InputValidator.requireNonNegativeInt(-1, "seuil"))
        );
    }

    @Test
    @DisplayName("parseTime accepte HH:mm et refuse un format invalide")
    void should_parse_time_or_throw() {
        assertAll(
                () -> assertEquals(LocalTime.of(8, 30),
                        InputValidator.parseTime("08:30", "heure")),
                () -> assertEquals(LocalTime.of(17, 0),
                        InputValidator.parseTime("17:00", "heure")),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> InputValidator.parseTime("25:99", "heure")),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> InputValidator.parseTime(" ", "heure"))
        );
    }

    @Test
    @DisplayName("check lève IllegalArgumentException si la condition est fausse")
    void should_throw_when_check_condition_is_false() {
        assertDoesNotThrow(() -> InputValidator.check(true, "message"));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> InputValidator.check(false, "condition violée"));
        assertEquals("condition violée", ex.getMessage());
    }
}

package com.orangia.validation;

import com.orangia.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LoginValidatorTest {

    @Test
    void classicAndAdminValidationShouldEnforceRules() {
        assertDoesNotThrow(() ->
                LoginValidator.validateClassicLogin("user.rh", "secret12".toCharArray()));

        assertThrows(BusinessException.class, () ->
                LoginValidator.validateClassicLogin(" ", "secret12".toCharArray()));
        assertThrows(BusinessException.class, () ->
                LoginValidator.validateClassicLogin("user.rh", new char[0]));

        assertDoesNotThrow(() ->
                LoginValidator.validateAdminLogin("admin", "secret12".toCharArray(), "ADM12345".toCharArray()));
        assertThrows(BusinessException.class, () ->
                LoginValidator.validateAdminLogin("admin", "secret12".toCharArray(), null));
        assertThrows(BusinessException.class, () ->
                LoginValidator.validateAdminCodeFormat("123".toCharArray()));
        assertThrows(BusinessException.class, () ->
                LoginValidator.validateAdminCodeFormat("ADM-1234!".toCharArray()));
    }
}

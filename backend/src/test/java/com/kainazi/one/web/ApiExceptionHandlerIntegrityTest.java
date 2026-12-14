package com.kainazi.one.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class ApiExceptionHandlerIntegrityTest {

    @Test
    void classifiesDuplicateForeignKeyCheckAndUnknown() {
        assertThat(ApiExceptionHandler.classifyIntegrity(
                        new DataIntegrityViolationException("Duplicate entry 'x' for key 'uk_users_email'")))
                .isEqualTo(ApiExceptionHandler.IntegrityKind.DUPLICATE);
        assertThat(ApiExceptionHandler.classifyIntegrity(new DataIntegrityViolationException(
                        "Cannot add or update a child row: a foreign key constraint fails")))
                .isEqualTo(ApiExceptionHandler.IntegrityKind.FOREIGN_KEY);
        assertThat(ApiExceptionHandler.classifyIntegrity(
                        new DataIntegrityViolationException("Check constraint 'chk_inventory_balances_on_hand' is violated")))
                .isEqualTo(ApiExceptionHandler.IntegrityKind.CHECK);
        assertThat(ApiExceptionHandler.classifyIntegrity(
                        new DataIntegrityViolationException("obscure persistence failure")))
                .isEqualTo(ApiExceptionHandler.IntegrityKind.UNKNOWN);
    }
}

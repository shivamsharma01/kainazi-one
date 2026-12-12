package com.kainazi.one.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ProductionSafetyValidatorTest {

    @Test
    void acceptsHttpsCorsAndTlsDatasource() {
        assertThatCode(() -> ProductionSafetyValidator.validateCors("https://app.example.com"))
                .doesNotThrowAnyException();
        assertThatCode(() -> ProductionSafetyValidator.validateDatasource(
                        "jdbc:mysql://db.example.com:3306/kainazi?useSSL=true&requireSSL=true",
                        "unique-production-db-password!!"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsWildcardAndLocalhostCors() {
        assertThatThrownBy(() -> ProductionSafetyValidator.validateCors("*"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("wildcard");
        assertThatThrownBy(() -> ProductionSafetyValidator.validateCors("http://localhost:4200"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("localhost");
        assertThatThrownBy(() -> ProductionSafetyValidator.validateCors("http://seller.example.com"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("https");
    }

    @Test
    void rejectsWeakDatasourceDefaults() {
        assertThatThrownBy(() -> ProductionSafetyValidator.validateDatasource(
                        "jdbc:mysql://localhost:3306/kainazi?useSSL=false", "kainazi"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> ProductionSafetyValidator.validateDatasource("", "strong-password-here"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SPRING_DATASOURCE_URL");
    }
}

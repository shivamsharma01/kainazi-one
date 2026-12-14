package com.kainazi.one.architecture;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.simpleNameEndingWith;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.kainazi.one.architecture.fixtures.IllegalOrderRepositoryBypass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Enforces repository ownership across business modules. Shared packages {@code crypto}, {@code storage},
 * {@code web}, {@code tenancy}, {@code security}, and {@code identity} are intentionally excluded so
 * credential encryption, label bytes, and auth filters may be reused.
 */
class ModuleBoundaryArchTest {

    private static final String[] BUSINESS_MODULES = {
        "com.kainazi.one.order",
        "com.kainazi.one.orderops",
        "com.kainazi.one.fulfillment",
        "com.kainazi.one.shipping",
        "com.kainazi.one.marketplace",
        "com.kainazi.one.inventory",
        "com.kainazi.one.channel",
        "com.kainazi.one.warehouse",
        "com.kainazi.one.returns",
        "com.kainazi.one.product"
    };

    private static JavaClasses production;

    @BeforeAll
    static void importProduction() {
        production = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.kainazi.one");
    }

    @Test
    void productionCodeRespectsRepositoryOwnership() {
        assertDoesNotThrow(() -> repositoryOwnershipRules().forEach(rule -> rule.check(production)));
    }

    @Test
    void forbiddenFixtureFailsRepositoryOwnershipRule() {
        JavaClasses fixture = new ClassFileImporter().importClasses(IllegalOrderRepositoryBypass.class);
        ArchRule rule = noClasses()
                .that()
                .resideInAPackage("com.kainazi.one.architecture.fixtures..")
                .should()
                .dependOnClassesThat(resideInAnyPackage("com.kainazi.one.order..")
                        .and(simpleNameEndingWith("Repository")));
        assertThrows(AssertionError.class, () -> rule.check(fixture));
    }

    private static java.util.List<ArchRule> repositoryOwnershipRules() {
        java.util.List<ArchRule> rules = new java.util.ArrayList<>();
        for (String module : BUSINESS_MODULES) {
            String[] foreign = java.util.Arrays.stream(BUSINESS_MODULES)
                    .filter(candidate -> !candidate.equals(module))
                    .map(candidate -> candidate + "..")
                    .toArray(String[]::new);
            rules.add(noClasses()
                    .that()
                    .resideInAPackage(module + "..")
                    .should()
                    .dependOnClassesThat(resideInAnyPackage(foreign).and(simpleNameEndingWith("Repository")))
                    .because(module + " must use owning module APIs instead of foreign repositories"));
        }
        return rules;
    }
}

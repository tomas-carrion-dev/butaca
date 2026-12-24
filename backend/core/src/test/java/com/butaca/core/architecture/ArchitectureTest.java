package com.butaca.core.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Each rule is checked twice: our code follows it, and a deliberate violation is detected. Without
 * the second check, a rule that matches nothing would always pass.
 */
class ArchitectureTest {

    private static final JavaClasses PRODUCTION = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.butaca");

    private static final JavaClasses TESTS = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.ONLY_INCLUDE_TESTS)
            .importPackages("com.butaca");

    private static final JavaClasses FIXTURES = new ClassFileImporter().importPackages("architecturefixtures");

    static Stream<Arguments> rules() {
        return Stream.of(
                Arguments.of("layers", ArchitectureRules.LAYERS_POINT_INWARDS, "DomainUsingInfrastructure"),
                Arguments.of("plain domain", ArchitectureRules.DOMAIN_IS_PLAIN_JAVA, "DomainUsingSpring"),
                Arguments.of(
                        "application technology",
                        ArchitectureRules.APPLICATION_IGNORES_EXTERNAL_TECHNOLOGY,
                        "ApplicationUsingSql"),
                Arguments.of("time", ArchitectureRules.DOMAIN_RECEIVES_TIME_AND_IDS, "DomainReadingClock"),
                Arguments.of("ids", ArchitectureRules.DOMAIN_RECEIVES_TIME_AND_IDS, "DomainCreatingIds"),
                Arguments.of("field injection", ArchitectureRules.DEPENDENCIES_USE_THE_CONSTRUCTOR, "FieldInjection"),
                Arguments.of("setter injection", ArchitectureRules.NO_SETTER_INJECTION, "SetterInjection"),
                Arguments.of("static state", ArchitectureRules.STATIC_FIELDS_ARE_FINAL, "MutableStaticState"),
                Arguments.of("floating point", ArchitectureRules.NO_FLOATING_POINT, "FloatingPointPrice"),
                Arguments.of("floating point in HTTP", ArchitectureRules.NO_FLOATING_POINT, "FloatingPointResponse"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rules")
    void productionCodeFollowsTheRule(String name, ArchRule rule, String violation) {
        rule.check(PRODUCTION);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rules")
    void ruleDetectsAViolation(String name, ArchRule rule, String violation) {
        assertThat(rule.evaluate(FIXTURES).getFailureReport().toString()).contains(violation);
    }

    @Test
    void packagesHaveNoCycles() {
        ArchitectureRules.noCyclesBetweenPackagesOf("com.butaca").check(PRODUCTION);
        assertThat(ArchitectureRules.noCyclesBetweenPackagesOf("architecturefixtures.cycle")
                        .evaluate(FIXTURES)
                        .hasViolation())
                .isTrue();
    }

    @Test
    void testsNeverSleep() {
        ArchitectureRules.NO_SLEEP.check(TESTS);
        assertThat(ArchitectureRules.NO_SLEEP.evaluate(FIXTURES).hasViolation()).isTrue();
    }

    @Test
    void importsAreNotEmpty() {
        assertThat(PRODUCTION).isNotEmpty();
        assertThat(TESTS).isNotEmpty();
    }
}

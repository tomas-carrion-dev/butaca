package com.butaca.core.architecture;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.domain.JavaCall;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.lang.ArchRule;
import java.util.Set;
import java.util.UUID;

/** The rules marked [CI: ArchUnit] in docs/engineering/standards.md. */
final class ArchitectureRules {

    private static final Set<String> FLOATING_POINT =
            Set.of("float", "double", Float.class.getName(), Double.class.getName());

    static final ArchRule LAYERS_POINT_INWARDS = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .withOptionalLayers(true)
            .layer("domain")
            .definedBy("..domain..")
            .layer("application")
            .definedBy("..application..")
            .layer("infrastructure")
            .definedBy("..infrastructure..")
            .whereLayer("infrastructure")
            .mayNotBeAccessedByAnyLayer()
            .whereLayer("application")
            .mayOnlyBeAccessedByLayers("infrastructure")
            .allowEmptyShould(true);

    static final ArchRule DOMAIN_IS_PLAIN_JAVA = classes()
            .that()
            .resideInAPackage("..domain..")
            .should()
            .onlyDependOnClassesThat(resideInAnyPackage("java..", "org.jspecify..", "com.butaca.shared..", "..domain..")
                    .or(describe("are primitives", JavaClass::isPrimitive))
                    .or(describe("are arrays", JavaClass::isArray)))
            .allowEmptyShould(true);

    static final ArchRule APPLICATION_IGNORES_EXTERNAL_TECHNOLOGY = noClasses()
            .that()
            .resideInAPackage("..application..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "java.net.http..",
                    "java.sql..",
                    "jakarta.persistence..",
                    "org.springframework.data..",
                    "org.springframework.http..",
                    "org.springframework.jdbc..",
                    "org.springframework.web..")
            .allowEmptyShould(true);

    static final ArchRule DOMAIN_RECEIVES_TIME_AND_IDS = noClasses()
            .that()
            .resideInAPackage("..domain..")
            .should()
            .callMethodWhere(describe("reads the clock or creates a random id", ArchitectureRules::isAmbientInput))
            .allowEmptyShould(true);

    static final ArchRule DEPENDENCIES_USE_THE_CONSTRUCTOR = noFields()
            .should()
            .beAnnotatedWith("org.springframework.beans.factory.annotation.Autowired")
            .orShould()
            .beAnnotatedWith("org.springframework.beans.factory.annotation.Value")
            .orShould()
            .beAnnotatedWith("jakarta.inject.Inject")
            .orShould()
            .beAnnotatedWith("jakarta.annotation.Resource")
            .allowEmptyShould(true);

    static final ArchRule NO_SETTER_INJECTION = noMethods()
            .should()
            .beAnnotatedWith("org.springframework.beans.factory.annotation.Autowired")
            .allowEmptyShould(true);

    static final ArchRule STATIC_FIELDS_ARE_FINAL =
            fields().that().areStatic().should().beFinal().allowEmptyShould(true);

    static final ArchRule NO_FLOATING_POINT = noFields()
            .that()
            .areDeclaredInClassesThat()
            .resideInAnyPackage(
                    "..domain..", "..infrastructure.http..", "com.butaca.shared..", "com.butaca.contracts..")
            .should()
            .haveRawType(describe("floating point", type -> FLOATING_POINT.contains(type.getName())))
            .allowEmptyShould(true);

    static final ArchRule NO_SLEEP = noClasses()
            .should()
            .callMethodWhere(describe("sleeps", call -> call.getName().equals("sleep")))
            .allowEmptyShould(true);

    private ArchitectureRules() {}

    /** Checks the direct subpackages of the given package. */
    static ArchRule noCyclesBetweenPackagesOf(String rootPackage) {
        return slices().matching(rootPackage + ".(**)")
                .should()
                .beFreeOfCycles()
                .allowEmptyShould(true);
    }

    private static boolean isAmbientInput(JavaCall<?> call) {
        boolean readsClock = call.getTargetOwner().getPackageName().equals("java.time")
                && Set.of("now", "millis", "instant").contains(call.getName());
        boolean readsSystemTime = call.getTargetOwner().isEquivalentTo(System.class)
                && Set.of("currentTimeMillis", "nanoTime").contains(call.getName());
        boolean createsId = call.getTargetOwner().isEquivalentTo(UUID.class)
                && call.getName().equals("randomUUID");
        return readsClock || readsSystemTime || createsId;
    }
}

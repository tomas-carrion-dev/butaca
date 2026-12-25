package com.butaca.provider;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

/** The witness of the payments cannot share code with what it checks. */
class IndependenceTest {

    /** The importer reads the whole classpath, so a dependency in the pom is enough to fail. */
    @Test
    void noOtherModuleOfButacaIsWithinReach() {
        assertThat(new ClassFileImporter().importPackages("com.butaca"))
                .isNotEmpty()
                .allSatisfy(type -> assertThat(type.getPackageName() + ".").startsWith("com.butaca.provider."));
    }
}

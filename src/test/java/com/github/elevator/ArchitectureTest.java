package com.github.elevator;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

@AnalyzeClasses(packages = "com.github.elevator", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule coreMustNotDependOnInfrastructure =
            noClasses()
                    .that().resideInAPackage("..core..")
                    .should().dependOnClassesThat().resideInAPackage("..infrastructure..");

    @ArchTest
    static final ArchRule coreMustNotDependOnSpring =
            noClasses()
                    .that().resideInAPackage("..core..")
                    .should().dependOnClassesThat().resideInAPackage("org.springframework..");

    /*
        Allowed to match nothing until the first summary goal has its package.
     */
    @ArchTest
    static final ArchRule useCasesMustNotDependOnEachOther =
            slices().matching("..core.usecase.(**)")
                    .should().notDependOnEachOther()
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule adaptersMustNotDependOnEachOther =
            slices().matching("..infrastructure.adapter.(*)..")
                    .should().notDependOnEachOther();

}

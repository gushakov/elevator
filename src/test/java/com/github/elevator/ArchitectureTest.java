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

    @ArchTest
    static final ArchRule useCasesMustNotDependOnEachOther =
            slices().matching("..core.usecase.(**)")
                    .should().notDependOnEachOther();

    @ArchTest
    static final ArchRule adaptersMustNotDependOnEachOther =
            slices().matching("..infrastructure.adapter.(*)..")
                    .should().notDependOnEachOther();

    /*
        The conflict which a versioned save can lose is raised by the persistence port and
        reacted to by the transaction port. It belongs to neither, and sits in a package
        of its own. This rule keeps it there: moved into the persistence port's package,
        it would make the transaction adapter depend on that package.
     */
    @ArchTest
    static final ArchRule transactionAdapterMustNotDependOnThePersistencePort =
            noClasses()
                    .that().resideInAPackage("..infrastructure.adapter.transaction..")
                    .should().dependOnClassesThat().resideInAPackage("..core.port.persistence..");

}

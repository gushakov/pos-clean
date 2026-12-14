package com.github.posclean;

import com.github.posclean.infrastructure.adapter.web.WebController;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

@AnalyzeClasses(packages = "com.github.posclean", importOptions = ImportOption.DoNotIncludeTests.class)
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
        The one-way flow, on the driving side: a handler method gives nothing back to
        Spring Web MVC to render.
     */

    @ArchTest
    static final ArchRule controllersAreDeclaredWithTheProjectStereotype =
            noClasses()
                    .that().areNotAnnotations()
                    .should().beAnnotatedWith(Controller.class)
                    .orShould().beAnnotatedWith(RestController.class);

    @ArchTest
    static final ArchRule controllerMethodsReturnNothing =
            methods()
                    .that().areDeclaredInClassesThat().areAnnotatedWith(WebController.class)
                    .and().arePublic()
                    .should().haveRawReturnType(void.class);

}

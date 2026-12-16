package com.github.posclean;

import com.github.posclean.infrastructure.adapter.web.WebController;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.base.DescribedPredicate.alwaysTrue;
import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.*;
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

    /*
        A subcase is recognised by its name: a package under core.usecase is a subcase's
        when it holds a class named *Subcase. The suffix carries the two rules below, so
        nothing else may be named that way.
     */
    static final DescribedPredicate<JavaClass> residesInAPackageHoldingASubcase =
            describe("resides in a package holding a subcase", javaClass ->
                    javaClass.getPackage().getClasses().stream()
                            .anyMatch(inSamePackage -> inSamePackage.getSimpleName().endsWith("Subcase")));

    /*
        A use case never depends on another use case. It may depend on a subcase, and
        only in that direction: a subcase which imports from the use case calling it
        still fails.
     */
    @ArchTest
    static final ArchRule useCasesMustNotDependOnEachOther =
            slices().matching("..core.usecase.(**)")
                    .should().notDependOnEachOther()
                    .ignoreDependency(alwaysTrue(), residesInAPackageHoldingASubcase);

    @ArchTest
    static final ArchRule subcasesResideWithTheUseCases =
            classes()
                    .that().haveSimpleNameEndingWith("Subcase")
                    .should().resideInAPackage("..core.usecase..");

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

    /*
        On the driven side: a presenter builds what a template shows from the options
        the use case handed over and from the facts of a model, read through its
        getters. It asks a model no yes-or-no question. What a sale accepts is the
        question the use case asked when it computed the options; answered a second
        time in the web adapter, it could be answered differently.

        A question is recognised by its shape: a method of a model which returns a
        boolean and is no getter. The predicates of a model are named for what it
        accepts (acceptsItems, canEndItemEntry), never is* or get*.
     */
    static final DescribedPredicate<JavaMethodCall> targetIsAQuestionAskedOfAModel =
            describe("target is a method of a model which returns a boolean and is no getter", call ->
                    call.getTargetOwner().getPackageName().startsWith("com.github.posclean.core.model")
                            && call.getTarget().getRawReturnType().isEquivalentTo(boolean.class)
                            && !call.getName().startsWith("is")
                            && !call.getName().startsWith("get")
                            && !call.getName().equals("equals"));

    @ArchTest
    static final ArchRule webAdapterAsksNoModelWhatItAccepts =
            noClasses()
                    .that().resideInAPackage("..infrastructure.adapter.web..")
                    .should().callMethodWhere(targetIsAQuestionAskedOfAModel);

}

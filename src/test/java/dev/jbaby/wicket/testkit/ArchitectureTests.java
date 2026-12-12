package dev.jbaby.wicket.testkit;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.EvaluationResult;
import org.apache.wicket.util.tester.BaseWicketTester;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.params.ParameterizedTest;

/// Keeps the main code within the brief's principles, and every test switched on and named in
/// the given/when/then form.
class ArchitectureTests {

    static final String BASE = "dev.jbaby.wicket.testkit";

    static final JavaClasses MAIN = new ClassFileImporter()
        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
        .importPackages(BASE);

    static final JavaClasses TESTS = new ClassFileImporter()
        .withImportOption(ImportOption.Predefined.ONLY_INCLUDE_TESTS)
        .importPackages(BASE);

    static final DescribedPredicate<JavaClass> CONTAIN_TESTS = DescribedPredicate.describe("contain tests",
        javaClass -> javaClass.getMethods().stream().anyMatch(ArchitectureTests::isTest));

    static boolean isTest(JavaMethod method) {
        return method.isAnnotatedWith(Test.class) || method.isAnnotatedWith(TestFactory.class)
            || method.isAnnotatedWith(ParameterizedTest.class);
    }

    /// The rule's violations, one per line, or none.
    static String violations(EvaluationResult result) {
        return String.join("\n", result.getFailureReport().getDetails());
    }

    @Test
    @DisplayName("the locator package uses wicket-core only, nothing from wicket-tester")
    void givenTheLocatorPackage_whenCheckingItsDependencies_thenNothingComesFromWicketTester() {
        // given
        var rule = noClasses().that().resideInAPackage(BASE + ".locator..")
            .should().dependOnClassesThat().resideInAPackage("org.apache.wicket.util.tester..")
            .because("the locating layer could become an artifact of its own");

        // when
        var result = rule.evaluate(MAIN);

        // then
        assertThat(violations(result)).isEmpty();
    }

    @Test
    @DisplayName("main code depends on the JDK, Wicket and opentest4j only")
    void givenTheMainCode_whenCheckingItsDependencies_thenItUsesOnlyTheJdkWicketAndOpentest4j() {
        // given
        var rule = classes().should().onlyDependOnClassesThat()
            .resideInAnyPackage("java..", "org.apache.wicket..", "org.opentest4j..", BASE + "..")
            .because("main code must not use JUnit, TestNG, Hamcrest, AssertJ or anything else;"
                + " opentest4j comes with wicket-tester, whose assertions throw its AssertionFailedError");

        // when
        var result = rule.evaluate(MAIN);

        // then
        assertThat(violations(result)).isEmpty();
    }

    @Test
    @DisplayName("no class extends a WicketTester")
    void givenTheMainCode_whenCheckingItsSuperclasses_thenNoClassExtendsAWicketTester() {
        // given
        var rule = noClasses().should().beAssignableTo(BaseWicketTester.class)
            .because("the testkit wraps a WicketTester instead of subclassing it");

        // when
        var result = rule.evaluate(MAIN);

        // then
        assertThat(violations(result)).isEmpty();
    }

    @Test
    @DisplayName("every method with a display name is a test that JUnit runs")
    void givenTheTests_whenCheckingDisplayNames_thenEachSitsOnATestJUnitRuns() {
        // given
        var rule = methods().that().areAnnotatedWith(DisplayName.class)
            .should().beAnnotatedWith(Test.class)
            .orShould().beAnnotatedWith(TestFactory.class)
            .orShould().beAnnotatedWith(ParameterizedTest.class)
            .because("only runnable tests can demonstrate a requirement");

        // when
        var result = rule.evaluate(TESTS);

        // then
        assertThat(violations(result)).isEmpty();
    }

    @Test
    @DisplayName("top-level classes with tests are named *Tests, so Maven runs them")
    void givenTheTopLevelTestClasses_whenCheckingTheirNames_thenEachEndsWithTests() {
        // given
        var rule = classes().that(CONTAIN_TESTS).and().areTopLevelClasses()
            .should().haveSimpleNameEndingWith("Tests")
            .because("surefire runs only classes named like that");

        // when
        var result = rule.evaluate(TESTS);

        // then
        assertThat(violations(result)).isEmpty();
    }

    @Test
    @DisplayName("inner classes with tests are non-static @Nested classes, so JUnit runs them")
    void givenTheInnerTestClasses_whenCheckingTheirDeclaration_thenEachIsANonStaticNestedClass() {
        // given
        var rule = classes().that(CONTAIN_TESTS).and().areMemberClasses()
            .should().beAnnotatedWith(Nested.class)
            .andShould().notHaveModifier(JavaModifier.STATIC)
            .because("JUnit runs an inner class's tests only if it is a non-static @Nested class");

        // when
        var result = rule.evaluate(TESTS);

        // then
        assertThat(violations(result)).isEmpty();
    }

    @Test
    @DisplayName("no test class is disabled")
    void givenTheTestClasses_whenCheckingForDisabled_thenNoneIsDisabled() {
        // given
        var rule = noClasses().should().beAnnotatedWith(Disabled.class)
            .because("a disabled test would still count as proving its requirement");

        // when
        var result = rule.evaluate(TESTS);

        // then
        assertThat(violations(result)).isEmpty();
    }

    @Test
    @DisplayName("no test method is disabled")
    void givenTheTestMethods_whenCheckingForDisabled_thenNoneIsDisabled() {
        // given
        var rule = noMethods().should().beAnnotatedWith(Disabled.class)
            .because("a disabled test would still count as proving its requirement");

        // when
        var result = rule.evaluate(TESTS);

        // then
        assertThat(violations(result)).isEmpty();
    }

    @Test
    @DisplayName("every test is named givenSomething_whenSomething_thenSomething")
    void givenTheTestMethods_whenCheckingTheirNames_thenEachIsNamedGivenWhenThen() {
        // given
        var rule = methods().that().areAnnotatedWith(Test.class)
            .or().areAnnotatedWith(TestFactory.class)
            .or().areAnnotatedWith(ParameterizedTest.class)
            .should().haveNameMatching("given[A-Z]\\w*_when[A-Z]\\w*_then[A-Z]\\w*")
            .because("the tests are the library's executable specification, read as given/when/then");

        // when
        var result = rule.evaluate(TESTS);

        // then
        assertThat(violations(result)).isEmpty();
    }
}

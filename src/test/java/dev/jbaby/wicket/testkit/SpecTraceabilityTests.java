package dev.jbaby.wicket.testkit;

import static java.util.stream.Collectors.counting;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toCollection;
import static java.util.stream.Collectors.toMap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/// Keeps every package's spec and its tests in step.
///
/// A requirement id in a package's `package-info.java` with no test in the same package naming
/// it at the start of its `@DisplayName` is a gap. A test naming an id that its package's spec
/// doesn't have is drift, also in a package without a spec. An id declared twice in one spec is
/// a duplicate. Each of them fails the build.
///
/// Tests belong to the spec of their own package only, not to a parent package's: the tests in
/// `locator` prove the `locator` spec, and both specs number their requirements from R1.
class SpecTraceabilityTests {

    static final Path MAIN = Path.of("src/main/java");

    static final Pattern REQUIREMENT = Pattern.compile(
        "^\\s*///\\s*-\\s*(R\\d+\\.\\d+)\\b", Pattern.MULTILINE);
    static final Pattern TESTED = Pattern.compile("^(R\\d+\\.\\d+)\\b");

    /// One test per package with a spec or with tests naming ids.
    @TestFactory
    Stream<DynamicTest> givenEachPackage_whenComparingItsSpecWithItsTests_thenTheyMatch() {
        var specs = declaredIds();
        var tests = testedIds();
        var packages = new TreeSet<>(specs.keySet());
        packages.addAll(tests.keySet());
        return packages.stream().map(name -> dynamicTest(name, () -> {
            // given
            var declared = specs.getOrDefault(name, List.of());
            var required = new TreeSet<>(declared);
            var tested = tests.getOrDefault(name, Set.of());

            // when
            var untested = without(required, tested);
            var unknown = without(tested, required);
            var repeated = duplicates(declared);

            // then
            assertAll(
                () -> assertThat(untested).as(name + ": requirements without a test").isEmpty(),
                () -> assertThat(unknown).as(name + ": tests without a requirement").isEmpty(),
                () -> assertThat(repeated).as(name + ": requirements declared twice").isEmpty());
        }));
    }

    /// The package's name, with dots.
    static String packageName(Path pkg) {
        return String.join(".", StreamSupport.stream(pkg.spliterator(), false).map(Path::toString).toList());
    }

    /// Keep duplicate declarations so the comparison can report them.
    static Map<String, List<String>> declaredIds() {
        try (var files = Files.walk(MAIN)) {
            return files.filter(file -> file.endsWith("package-info.java"))
                .collect(toMap(file -> packageName(MAIN.relativize(file.getParent())),
                    file -> matches(REQUIREMENT, file)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /// Use the compiled methods already imported for the architecture checks. A display
    /// name in a comment or a string literal cannot stand in for a test.
    static Map<String, Set<String>> testedIds() {
        var tested = new HashMap<String, Set<String>>();
        for (var type : ArchitectureTests.TESTS) {
            for (var method : type.getMethods()) {
                if (ArchitectureTests.isTest(method) && method.isAnnotatedWith(DisplayName.class)) {
                    var name = method.getAnnotationOfType(DisplayName.class).value();
                    var match = TESTED.matcher(name);
                    if (match.find()) {
                        tested.computeIfAbsent(type.getPackageName(), key -> new TreeSet<>()).add(match.group(1));
                    }
                }
            }
        }
        return tested;
    }

    static List<String> matches(Pattern pattern, Path file) {
        try {
            return pattern.matcher(Files.readString(file)).results()
                .map(match -> match.group(1))
                .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Set<String> without(Set<String> these, Set<String> those) {
        var rest = new TreeSet<>(these);
        rest.removeAll(those);
        return rest;
    }

    static Set<String> duplicates(List<String> ids) {
        return ids.stream()
            .collect(groupingBy(id -> id, counting()))
            .entrySet().stream()
            .filter(entry -> entry.getValue() > 1)
            .map(Map.Entry::getKey)
            .collect(toCollection(TreeSet::new));
    }
}

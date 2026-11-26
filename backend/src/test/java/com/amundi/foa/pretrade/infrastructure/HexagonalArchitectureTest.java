package com.amundi.foa.pretrade.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Enforces the dependency rule: domain and application are plain Java and never depend on outer layers.
 */
class HexagonalArchitectureTest {

    private static final Path ROOT = Path.of("src/main/java/com/amundi/foa/pretrade");
    private static final List<String> FRAMEWORKS = List.of(
            "org.springframework", "com.fasterxml", "jakarta.", "javax.", "org.slf4j", "lombok");

    @Test
    void domain_depends_on_nothing_but_the_jdk_and_itself() {
        assertThat(importsOf("domain"))
                .noneMatch(line -> FRAMEWORKS.stream().anyMatch(line::contains))
                .noneMatch(line -> line.contains(".pretrade.application"))
                .noneMatch(line -> line.contains(".pretrade.infrastructure"));
    }

    @Test
    void application_depends_only_on_the_domain() {
        assertThat(importsOf("application"))
                .noneMatch(line -> FRAMEWORKS.stream().anyMatch(line::contains))
                .noneMatch(line -> line.contains(".pretrade.infrastructure"));
    }

    @Test
    void domain_and_application_carry_no_framework_annotation() {
        assertThat(Stream.concat(sourcesOf("domain"), sourcesOf("application")))
                .noneMatch(source -> source.contains("@Component") || source.contains("@Service")
                        || source.contains("@Autowired") || source.contains("@Transactional"));
    }

    private static List<String> importsOf(String layer) {
        return sourcesOf(layer).flatMap(String::lines).filter(line -> line.startsWith("import ")).toList();
    }

    private static Stream<String> sourcesOf(String layer) {
        Path folder = ROOT.resolve(layer);
        assertThat(folder).isDirectory();
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(path -> path.toString().endsWith(".java")).map(HexagonalArchitectureTest::read).toList().stream();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
